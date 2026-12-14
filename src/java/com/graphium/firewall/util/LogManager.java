/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.graphium.firewall.util;

import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LogManager {
    private static final int MAX_LOG_ENTRIES = 200;
    private static final List<LogEntry> logBuffer = new ArrayList<>();
    private static OnNewLogListener logListener;

    public static class LogEntry {
        public final long timestamp;
        public final String level;
        public final String tag;
        public final String message;

        public LogEntry(long timestamp, String level, String tag, String message) {
            this.timestamp = timestamp;
            this.level = level;
            this.tag = tag;
            this.message = message;
        }

        public String getFormatted() {
            String time = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(timestamp));
            return String.format(Locale.US, "[%s] %s/%s: %s", time, level, tag, message);
        }
    }

    public interface OnNewLogListener {
        void onNewLog(LogEntry entry);
    }

    public static synchronized void setOnNewLogListener(OnNewLogListener listener) {
        logListener = listener;
    }

    public static synchronized void d(String tag, String message) {
        Log.d(tag, message);
        addEntry("D", tag, message);
    }

    public static synchronized void i(String tag, String message) {
        Log.i(tag, message);
        addEntry("I", tag, message);
    }

    public static synchronized void w(String tag, String message) {
        Log.w(tag, message);
        addEntry("W", tag, message);
    }

    public static synchronized void e(String tag, String message) {
        Log.e(tag, message);
        addEntry("E", tag, message);
    }

    private static void addEntry(String level, String tag, String message) {
        LogEntry entry = new LogEntry(System.currentTimeMillis(), level, tag, message);
        logBuffer.add(entry);
        if (logBuffer.size() > MAX_LOG_ENTRIES) {
            logBuffer.remove(0);
        }
        if (logListener != null) {
            logListener.onNewLog(entry);
        }
    }

    public static synchronized List<LogEntry> getLogs() {
        return new ArrayList<>(logBuffer);
    }

    public static synchronized String getFormattedLogs() {
        StringBuilder sb = new StringBuilder();
        for (LogEntry entry : logBuffer) {
            sb.append(entry.getFormatted()).append("\n");
        }
        return sb.toString();
    }

    public static synchronized void clear() {
        logBuffer.clear();
    }
}
