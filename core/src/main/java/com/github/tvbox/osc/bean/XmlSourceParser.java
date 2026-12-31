package com.github.tvbox.osc.bean;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Locale;

/**
 * XML 源（type=0，MacCMS rss 格式）手写解析，替代旧反射库填值。
 *
 * 结构：rss &gt; class &gt; ty[id 属性]=分类名；rss &gt; list[page/pagecount/
 * pagesize/recordcount 属性] &gt; video &gt; last/id/tid/name/type/pic/lang/
 * area/year/state/note/actor/director/des/tag/action，及 dl &gt; dd[flag 属性]
 * =播放地址串；rss &gt; msg。
 *
 * 与旧反射解析行为的差异（均为放宽，不收紧）：
 * - 未知元素忽略（同旧 ignoreUnknownElements）；空/非数字的 int 字段与分页
 *   属性记 0，不再整页解析失败（旧代码靠字符串替换 &lt;year&gt;&lt;/year&gt;
 *   打补丁，其余空 int 仍会整页失败）。
 * - 叶子文本首尾空白裁掉；CDATA、实体转义由 XmlPullParser 原生处理。
 * - 裸 &amp;（非合法实体）预转义，CDATA 段内不动（同 Danmu 弹幕解析的
 *   escapeIllegalEntities 口径，并补上 CDATA 跳过）。
 * - 命名空间：先按命名空间感知解析（取本地名），失败且一无所获时按
 *   无命名空间重试并剥前缀，未声明前缀也能读。
 * - 属性名大小写不敏感，pageCount/page_count 等变体归一；ty/dd 的
 *   id/flag 也认 name/type 等常见变体属性，video 字段认 vod_ 前缀别名。
 * - 文档前有 BOM/杂质文本时从第一个 &lt; 起读；根元素除 rss 外也认
 *   直接的 list/class。HTML 错误页等无 rss/list/class 结构返回 null。
 * - 中途截断/畸形：已完整读到的分类/影片保留返回（未闭合的当前影片
 *   有 id 或 name 也保留），一无所获才返回 null，调用方按旧失败路径处理。
 *   外部实体不解析（XmlPullParser 本就不取外部 DTD），无 XXE 面。
 */
public final class XmlSourceParser {

    private XmlSourceParser() {
    }

    /** 分类+首页推荐（sortXml 路径）。失败返回 null。 */
    public static AbsSortXml parseSort(String xml) {
        Result result = parse(xml);
        if (result == null) return null;
        AbsSortXml data = new AbsSortXml();
        data.classes = result.classes;
        data.list = result.list;
        if (data.classes != null && data.classes.sortList != null) {
            for (MovieSort.SortData sort : data.classes.sortList) {
                if (sort.filters == null) sort.filters = new ArrayList<>();
            }
        }
        return data;
    }

    /** 列表/详情/搜索（xml 路径）。失败返回 null。 */
    public static AbsXml parseList(String xml) {
        Result result = parse(xml);
        if (result == null) return null;
        AbsXml data = new AbsXml();
        data.movie = result.list;
        data.msg = result.msg;
        return data;
    }

    private static final class Result {
        MovieSort classes;
        Movie list;
        String msg;
        boolean complete;

        boolean hasContent() {
            return (classes != null && classes.sortList != null && !classes.sortList.isEmpty())
                    || (list != null && list.videoList != null && !list.videoList.isEmpty())
                    || (msg != null && !msg.isEmpty());
        }
    }

    private static Result parse(String xml) {
        if (xml == null) return null;
        String text = prepare(xml);
        if (text == null) return null;
        Result result = parseOnce(text, true);
        if (result == null || (!result.complete && !result.hasContent())) {
            Result retry = parseOnce(text, false);
            if (retry != null && (result == null || retry.complete || retry.hasContent())) {
                result = retry;
            }
        }
        // 完整读完的空 rss 是合法空结果（搜索无结果），照旧返回空数据；
        // 畸形且一无所获才算失败。
        return result != null && (result.complete || result.hasContent()) ? result : null;
    }

    /** 去 BOM 与首个 '<' 前的杂质，裸 & 预转义；无 '<' 返回 null。 */
    private static String prepare(String xml) {
        int start = xml.indexOf('<');
        if (start < 0) return null;
        String text = start == 0 ? xml : xml.substring(start);
        return escapeIllegalEntities(text);
    }

    private static Result parseOnce(String xml, boolean namespaceAware) {
        Result result = new Result();
        MovieSort.SortData currentSort = null;
        Movie.Video currentVideo = null;
        Movie.Video.UrlBean.UrlInfo currentUrl = null;
        // 叶子文本捕获：目标字段名 + 捕获起始深度，嵌套未知标签的文本一并收
        String captureField = null;
        int captureDepth = -1;
        StringBuilder captureText = null;
        int depth = 0;
        boolean sawRoot = false;
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, namespaceAware);
            parser.setInput(new StringReader(xml));
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    depth++;
                    String name = localName(parser.getName());
                    if (!sawRoot) {
                        sawRoot = true;
                        if (!"rss".equals(name) && !"list".equals(name) && !"class".equals(name)) {
                            return null;
                        }
                    }
                    if (captureField == null) {
                        switch (name) {
                            case "class":
                                if (result.classes == null) {
                                    result.classes = new MovieSort();
                                    result.classes.sortList = new ArrayList<>();
                                }
                                break;
                            case "ty":
                                if (result.classes != null) {
                                    currentSort = new MovieSort.SortData();
                                    currentSort.id = attr(parser, "id", "typeid", "tid");
                                    captureField = "ty";
                                    captureDepth = depth;
                                    captureText = new StringBuilder();
                                }
                                break;
                            case "list":
                                if (result.list == null) {
                                    result.list = new Movie();
                                    result.list.page = parseInt(attr(parser, "page"));
                                    result.list.pagecount = parseInt(attr(parser, "pagecount"));
                                    result.list.pagesize = parseInt(attr(parser, "pagesize"));
                                    result.list.recordcount = parseInt(attr(parser, "recordcount"));
                                    result.list.videoList = new ArrayList<>();
                                }
                                break;
                            case "video":
                                if (result.list != null && currentVideo == null) {
                                    currentVideo = new Movie.Video();
                                }
                                break;
                            case "dl":
                                if (currentVideo != null && currentVideo.urlBean == null) {
                                    currentVideo.urlBean = new Movie.Video.UrlBean();
                                    currentVideo.urlBean.infoList = new ArrayList<>();
                                }
                                break;
                            case "dd":
                                if (currentVideo != null && currentVideo.urlBean != null) {
                                    currentUrl = new Movie.Video.UrlBean.UrlInfo();
                                    String flag = attr(parser, "flag", "name", "type", "from");
                                    currentUrl.flag = flag == null ? "" : flag;
                                    captureField = "dd";
                                    captureDepth = depth;
                                    captureText = new StringBuilder();
                                }
                                break;
                            case "msg":
                                captureField = "msg";
                                captureDepth = depth;
                                captureText = new StringBuilder();
                                break;
                            default:
                                if (currentVideo != null && isVideoField(name)) {
                                    captureField = name;
                                    captureDepth = depth;
                                    captureText = new StringBuilder();
                                }
                                break;
                        }
                    }
                } else if (event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT) {
                    if (captureText != null && parser.getText() != null) {
                        captureText.append(parser.getText());
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    String name = localName(parser.getName());
                    if (captureField != null && depth == captureDepth
                            && captureField.equals(name)) {
                        String value = captureText.toString().trim();
                        switch (captureField) {
                            case "ty":
                                if (currentSort != null) {
                                    // <ty id><name>..</name></ty> 变体下文本即分类名
                                    if (currentSort.name == null || currentSort.name.isEmpty()) {
                                        currentSort.name = value;
                                    }
                                    result.classes.sortList.add(currentSort);
                                    currentSort = null;
                                }
                                break;
                            case "dd":
                                if (currentUrl != null) {
                                    currentUrl.urls = value;
                                    currentVideo.urlBean.infoList.add(currentUrl);
                                    currentUrl = null;
                                }
                                break;
                            case "msg":
                                result.msg = value;
                                break;
                            default:
                                if (currentVideo != null) setVideoField(currentVideo, captureField, value);
                                break;
                        }
                        captureField = null;
                        captureText = null;
                        captureDepth = -1;
                    } else if ("video".equals(name) && currentVideo != null) {
                        result.list.videoList.add(currentVideo);
                        currentVideo = null;
                    }
                    depth--;
                }
                event = parser.next();
            }
            result.complete = true;
        } catch (Throwable ignored) {
            // 畸形/截断：落到下方保留已完整读到的部分
        }
        // 未闭合的当前影片：有 id 或 name 就保留（截断尾巴不丢整页）
        if (currentVideo != null && result.list != null && result.list.videoList != null
                && ((currentVideo.id != null && !currentVideo.id.isEmpty())
                || (currentVideo.name != null && !currentVideo.name.isEmpty()))) {
            result.list.videoList.add(currentVideo);
        }
        return sawRoot ? result : null;
    }

    private static boolean isVideoField(String name) {
        switch (stripVodPrefix(name)) {
            case "last": case "id": case "tid": case "name": case "type":
            case "pic": case "lang": case "area": case "year": case "state":
            case "note": case "actor": case "director": case "des":
            case "tag": case "action":
                return true;
            default:
                return false;
        }
    }

    private static void setVideoField(Movie.Video video, String name, String value) {
        switch (stripVodPrefix(name)) {
            case "last": video.last = value; break;
            case "id": video.id = value; break;
            case "tid": video.tid = parseInt(value); break;
            case "name": video.name = value; break;
            case "type": video.type = value; break;
            case "pic": video.pic = value; break;
            case "lang": video.lang = value; break;
            case "area": video.area = value; break;
            case "year": video.year = parseInt(value); break;
            case "state": video.state = value; break;
            case "note": video.note = value; break;
            case "actor": video.actor = value; break;
            case "director": video.director = value; break;
            case "des": video.des = value; break;
            case "tag": video.tag = value; break;
            case "action": video.action = value; break;
            default: break;
        }
    }

    private static String stripVodPrefix(String name) {
        return name.startsWith("vod_") ? name.substring(4) : name;
    }

    /** 本地名小写化；无命名空间模式下剥掉前缀。 */
    private static String localName(String name) {
        if (name == null) return "";
        int colon = name.lastIndexOf(':');
        if (colon >= 0) name = name.substring(colon + 1);
        return name.toLowerCase(Locale.ROOT);
    }

    /** 属性按归一化名（小写、去下划线）匹配，依次试候选名。 */
    private static String attr(XmlPullParser parser, String... candidates) {
        for (String candidate : candidates) {
            String wanted = normalize(candidate);
            for (int i = 0; i < parser.getAttributeCount(); i++) {
                if (wanted.equals(normalize(localName(parser.getAttributeName(i))))) {
                    return parser.getAttributeValue(i);
                }
            }
        }
        return null;
    }

    private static String normalize(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }

    /** 空/非数字记 0；"2024年" 取首个整数段。 */
    private static int parseInt(String value) {
        if (value == null) return 0;
        int i = 0;
        int length = value.length();
        while (i < length && !Character.isDigit(value.charAt(i)) && value.charAt(i) != '-') i++;
        int start = i;
        if (i < length && value.charAt(i) == '-') i++;
        while (i < length && Character.isDigit(value.charAt(i))) i++;
        if (i == start || (i == start + 1 && value.charAt(start) == '-')) return 0;
        try {
            return Integer.parseInt(value.substring(start, i));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * 裸 & 预转义（Danmu 同款口径），但跳过 CDATA 段——段内 & 是原文，
     * 转义会改内容。注释段同理跳过。
     */
    private static String escapeIllegalEntities(String xml) {
        StringBuilder builder = null;
        int length = xml.length();
        int i = 0;
        while (i < length) {
            if (xml.startsWith("<![CDATA[", i)) {
                int end = xml.indexOf("]]>", i + 9);
                int stop = end < 0 ? length : end + 3;
                if (builder != null) builder.append(xml, i, stop);
                i = stop;
                continue;
            }
            if (xml.startsWith("<!--", i)) {
                int end = xml.indexOf("-->", i + 4);
                int stop = end < 0 ? length : end + 3;
                if (builder != null) builder.append(xml, i, stop);
                i = stop;
                continue;
            }
            char ch = xml.charAt(i);
            if (ch == '&' && !isLegalEntity(xml, i + 1)) {
                if (builder == null) {
                    builder = new StringBuilder(length + 16);
                    builder.append(xml, 0, i);
                }
                builder.append("&amp;");
            } else if (builder != null) {
                builder.append(ch);
            }
            i++;
        }
        return builder == null ? xml : builder.toString();
    }

    private static boolean isLegalEntity(String text, int start) {
        int end = text.indexOf(';', start);
        if (end < 0 || end - start > 10) return false;
        String entity = text.substring(start, end);
        if ("amp".equals(entity) || "lt".equals(entity) || "gt".equals(entity)
                || "quot".equals(entity) || "apos".equals(entity)) {
            return true;
        }
        if (entity.startsWith("#x") || entity.startsWith("#X")) {
            return isNumber(entity, 2, true);
        }
        return entity.startsWith("#") && isNumber(entity, 1, false);
    }

    private static boolean isNumber(String text, int start, boolean hex) {
        if (text.length() <= start) return false;
        for (int i = start; i < text.length(); i++) {
            char ch = text.charAt(i);
            boolean ok = Character.isDigit(ch)
                    || (hex && ((ch >= 'a' && ch <= 'f') || (ch >= 'A' && ch <= 'F')));
            if (!ok) return false;
        }
        return true;
    }
}
