package com.github.catvod.net;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.util.OkGoHelper;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.Dns;

/**
 * 全应用唯一的共享解析器（深层优化三批）：此前默认/媒体客户端走
 * OkGoHelper.CustomDns（只认配置 hosts 精确匹配）、源/py 客户端走这里的
 * OkDns（只认 addAll 注入的子串匹配，且从没人注入过），同一主机两条链路
 * 可能解析出不同结果，hosts 对源请求实际不生效。现合并为一个实例：
 * 配置 hosts 精确匹配优先，其次 addAll 子串匹配（jar 源经 Spider.safeDns
 * 注入的兼容口径保留），IP 字面量直通，最后统一走 DoH/系统 DNS。
 * 所有客户端（默认/noRedirect/媒体/源/py/封面/小客户端）共用同一实例，
 * 改 DoH/hosts 不用逐个客户端换解析器。
 */
public class OkDns implements Dns {

    private final ConcurrentHashMap<String, String> injectedHosts = new ConcurrentHashMap<>();

    public void addAll(List<String> hosts) {
        if (hosts == null) return;
        for (String host : hosts) {
            if (host == null) continue;
            String[] splits = host.split("=", 2);
            if (splits.length == 2) injectedHosts.put(splits[0].trim(), splits[1].trim());
        }
    }

    public void clear() {
        injectedHosts.clear();
    }

    private String mapHost(String hostname) {
        Map<String, String> hosts = OkGoHelper.myHosts;
        if (hosts == null) hosts = ApiConfig.get().getMyHost();
        if (hosts != null && !hosts.isEmpty()) {
            String exact = hosts.get(hostname);
            if (exact != null) return exact;
        }
        String injected = injectedHosts.get(hostname);
        if (injected != null) return injected;
        for (Map.Entry<String, String> entry : injectedHosts.entrySet()) {
            if (hostname.contains(entry.getKey())) return entry.getValue();
        }
        return hostname;
    }

    @NonNull
    @Override
    public List<InetAddress> lookup(@NonNull String hostname) throws UnknownHostException {
        String mapped = mapHost(hostname);
        if (isIpLiteral(mapped)) {
            return Collections.singletonList(InetAddress.getByName(mapped));
        }
        // 懒建后首次解析可能发生在客户端建成之前：先确保 DoH 已建，
        // 别静默退回系统 DNS 绕过 DoH 设置（App 没起来时 dnsOverHttps 返回 null）
        okhttp3.dnsoverhttps.DnsOverHttps doh = OkGoHelper.dnsOverHttps();
        Dns dns = doh != null ? doh : Dns.SYSTEM;
        return dns.lookup(mapped);
    }

    // 简单判断减少开销（原 CustomDns 口径）
    private static boolean isIpLiteral(String str) {
        if (str.indexOf('.') > 0) return isValidIPv4(str);
        return str.indexOf(':') > 0;
    }

    private static boolean isValidIPv4(String str) {
        String[] parts = str.split("\\.");
        if (parts.length != 4) return false;
        for (String part : parts) {
            try {
                Integer.parseInt(part);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }
}
