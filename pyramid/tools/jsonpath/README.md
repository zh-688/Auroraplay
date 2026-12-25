# jsonpath 0.82.2（vendored）

`jsonpath.py` 是 PyPI 上 `jsonpath==0.82.2` 源码包里的单文件模块，原样入库（MIT 许可，许可全文在文件头注释里）。

这个包只有源码包、没有现成 wheel，Chaquopy 的 pip 不能现编；以前靠构建时 `pip wheel` 现打，要联网下载构建工具（setuptools/wheel），网络或 pip 版本出问题就整构建失败且报错不全。现在 `pyramid/build.gradle` 的 `buildJsonpathWheel` 任务直接用这份源码在本地打包 wheel，不走 pip、不联网、不依赖 setuptools。

升级版本时：换掉 `jsonpath.py`，同步改 `build.gradle` 里的版本号和 `requirements-lock.txt`。
