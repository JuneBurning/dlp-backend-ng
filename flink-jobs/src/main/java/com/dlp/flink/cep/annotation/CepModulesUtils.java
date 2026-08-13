package com.dlp.flink.cep.annotation;

import com.dlp.flink.cep.CepModuleInterface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * 包内类扫描器（移植自 secbrain {@code CepModulesUtils}，JDK 17 + shaded-jar 兼容）。
 *
 * <p>同时支持两种 classpath 形态：
 * <ul>
 *   <li>开发期目录：{@code file:/.../classes/com/dlp/flink/cep/netsec}</li>
 *   <li>运行期 shaded jar：{@code jar:file:/.../flink-jobs.jar!/com/dlp/flink/cep/netsec}</li>
 * </ul>
 * 扫描指定包（递归）下所有 .class，过滤带 {@link CepModule} 注解的类。
 */
final class CepModulesUtils {

    private static final Logger log = LoggerFactory.getLogger(CepModulesUtils.class);

    /** 返回包下带指定注解的全部类。 */
    static Set<Class<?>> scanAnnotated(String pkgName, Class<? extends java.lang.annotation.Annotation> annotation) {
        List<String> classNames = collectClassNames(pkgName);
        Set<Class<?>> result = new LinkedHashSet<>();
        for (String name : classNames) {
            Class<?> c = tryLoad(name, pkgName);
            if (c == null) {
                continue;
            }
            if (c.isAnnotationPresent(annotation) && !c.isInterface() && !java.lang.reflect.Proxy.isProxyClass(c)) {
                result.add(c);
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    static List<CepModuleInterface> instantiate(Set<Class<?>> classes) {
        List<CepModuleInterface> modules = new ArrayList<>();
        for (Class<?> c : classes) {
            try {
                Object o = c.getDeclaredConstructor().newInstance();
                if (o instanceof CepModuleInterface m) {
                    modules.add(m);
                }
            } catch (Exception e) {
                log.warn("CEP 模块实例化失败 {}: {}", c.getName(), e.getMessage());
            }
        }
        return modules;
    }

    private static List<String> collectClassNames(String pkgName) {
        String pkgPath = pkgName.replace('.', '/');
        List<String> names = new ArrayList<>();
        try {
            Enumeration<URL> resources = Thread.currentThread().getContextClassLoader()
                    .getResources(pkgPath);
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                String protocol = url.getProtocol();
                if ("file".equals(protocol)) {
                    collectFromDir(new File(url.getFile()), pkgName, true, names);
                } else if ("jar".equals(protocol)) {
                    collectFromJar(url, pkgPath, names);
                }
            }
        } catch (IOException e) {
            log.warn("扫描包 {} 失败: {}", pkgName, e.getMessage());
        }
        return names;
    }

    private static void collectFromDir(File dir, String pkgName, boolean recursive, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                if (recursive) {
                    collectFromDir(f, pkgName + "." + f.getName(), true, out);
                }
            } else if (f.getName().endsWith(".class")) {
                String simple = f.getName().substring(0, f.getName().length() - ".class".length());
                out.add(pkgName + "." + simple);
            }
        }
    }

    private static void collectFromJar(URL jarUrl, String pkgPath, List<String> out) {
        String path = jarUrl.getFile();
        int bang = path.indexOf('!');
        if (bang < 0) {
            return;
        }
        String jarPath = path.substring(0, bang).replace("file:", "");
        if (jarPath.startsWith("//")) {
            jarPath = jarPath.substring(1);
        }
        String prefix = pkgPath + "/";
        try (JarFile jar = new JarFile(jarPath)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                String n = e.getName();
                if (n.startsWith(prefix) && n.endsWith(".class") && !n.contains("$")) {
                    String cls = n.substring(0, n.length() - ".class".length()).replace('/', '.');
                    out.add(cls);
                }
            }
        } catch (IOException ex) {
            log.warn("读取 jar 失败 {}: {}", jarPath, ex.getMessage());
        }
    }

    private static Class<?> tryLoad(String name, String pkgName) {
        try {
            return Class.forName(name, false, Thread.currentThread().getContextClassLoader());
        } catch (Throwable t) {
            // 忽略不可加载类（如 inner helper），不中断扫描
            return null;
        }
    }

    private CepModulesUtils() {
    }
}
