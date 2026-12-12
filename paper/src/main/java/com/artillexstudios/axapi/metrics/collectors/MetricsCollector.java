package com.artillexstudios.axapi.metrics.collectors;

import com.artillexstudios.axapi.utils.Version;
import com.google.gson.JsonArray;

public interface MetricsCollector {

    void collect(JsonArray data);

    static Class<?> getOshiClass(String className) throws ClassNotFoundException {
        return Version.getServerVersion().isNewerThanOrEqualTo(Version.v26_4) ? Class.forName("oshi.ffm." + className) : Class.forName("oshi." + className);
    }
}
