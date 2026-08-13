package com.dlp.platform.xdr;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** XDR 检测服务域。 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class XdrServiceApplication {
    public static void main(String[] args) { SpringApplication.run(XdrServiceApplication.class, args); }
}
