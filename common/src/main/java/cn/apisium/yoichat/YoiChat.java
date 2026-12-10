package cn.apisium.yoichat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class YoiChat {
    public static final String ID = "yoichat";
    private static final Logger LOGGER = LoggerFactory.getLogger(ID);

    private YoiChat() {}

    public static void initialize(String loader) {
        LOGGER.info("YoiChat loaded on {}.", loader);
    }

    public static void onServerStarted() {
        LOGGER.info("YoiChat server started.");
    }
}
