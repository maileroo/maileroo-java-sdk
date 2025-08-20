package com.maileroo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public record Attachment(String fileName, String contentBase64, String contentType, boolean inline) {

    public Attachment(String fileName, String contentBase64, String contentType, boolean inline) {

        if (fileName == null || fileName.isEmpty()) {
            throw new IllegalArgumentException("file_name is required.");
        }

        if (contentBase64 == null || contentBase64.isEmpty()) {
            throw new IllegalArgumentException("content must be a non-empty base64 string.");
        }

        this.fileName = fileName;
        this.contentBase64 = contentBase64;
        this.contentType = (contentType == null || contentType.isBlank()) ? "application/octet-stream" : contentType;
        this.inline = inline;

    }

    public static Attachment fromContent(String fileName, String content, String contentType, boolean inline, boolean isBase64) {

        if (content == null) throw new IllegalArgumentException("content must be a string.");

        byte[] bytes = isBase64 ? Base64.getDecoder().decode(content) : content.getBytes(StandardCharsets.UTF_8);

        return fromBytes(fileName, bytes, contentType, inline);

    }

    public static Attachment fromBytes(String fileName, byte[] bytes, String contentType, boolean inline) {

        if (bytes == null) throw new IllegalArgumentException("bytes cannot be null.");

        String detected = (contentType != null && !contentType.isBlank()) ? contentType : "application/octet-stream";
        String b64 = Base64.getEncoder().encodeToString(bytes);

        return new Attachment(fileName, b64, detected, inline);

    }

    public static Attachment fromStream(String fileName, InputStream stream, String contentType, boolean inline) throws IOException {

        if (stream == null) throw new IllegalArgumentException("stream must be non-null.");

        byte[] bytes = stream.readAllBytes();

        return fromBytes(fileName, bytes, contentType, inline);

    }

    public static Attachment fromFile(Path path, String contentType, boolean inline) throws IOException {

        if (path == null || !Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new IllegalArgumentException("path must be a readable file.");
        }

        String fileName = path.getFileName().toString();
        byte[] bytes = Files.readAllBytes(path);
        String detected = contentType;

        if (detected == null || detected.isBlank()) {
            detected = Files.probeContentType(path);
            if (detected == null) detected = detectMimeFromExtension(fileName);
            if (detected == null) detected = "application/octet-stream";
        }

        String b64 = Base64.getEncoder().encodeToString(bytes);

        return new Attachment(fileName, b64, detected, inline);

    }

    public Map<String, Object> toMap() {

        Map<String, Object> m = new HashMap<>();
        m.put("file_name", fileName);
        m.put("content_type", contentType == null ? "application/octet-stream" : contentType);
        m.put("content", contentBase64);
        m.put("inline", inline);

        return m;

    }

    private static String detectMimeFromExtension(String fileName) {

        String ext = fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase() : "";

        return MIME.get(ext);

    }

    private static final Map<String, String> MIME = Map.<String, String>ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("bmp", "image/bmp"),
            Map.entry("webp", "image/webp"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("tiff", "image/tiff"),
            Map.entry("ico", "image/x-icon"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("odt", "application/vnd.oasis.opendocument.text"),
            Map.entry("ods", "application/vnd.oasis.opendocument.spreadsheet"),
            Map.entry("odp", "application/vnd.oasis.opendocument.presentation"),
            Map.entry("rtf", "application/rtf"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("tsv", "text/tab-separated-values"),
            Map.entry("json", "application/json"),
            Map.entry("xml", "application/xml"),
            Map.entry("html", "text/html"),
            Map.entry("htm", "text/html"),
            Map.entry("md", "text/markdown"),
            Map.entry("zip", "application/zip"),
            Map.entry("tar", "application/x-tar"),
            Map.entry("gz", "application/gzip"),
            Map.entry("tgz", "application/gzip"),
            Map.entry("rar", "application/vnd.rar"),
            Map.entry("7z", "application/x-7z-compressed"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("ogg", "audio/ogg"),
            Map.entry("m4a", "audio/mp4"),
            Map.entry("flac", "audio/flac"),
            Map.entry("aac", "audio/aac"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("webm", "video/webm"),
            Map.entry("mov", "video/quicktime"),
            Map.entry("avi", "video/x-msvideo"),
            Map.entry("mkv", "video/x-matroska"),
            Map.entry("flv", "video/x-flv"),
            Map.entry("wmv", "video/x-ms-wmv"),
            Map.entry("m4v", "video/x-m4v"),
            Map.entry("woff", "font/woff"),
            Map.entry("woff2", "font/woff2"),
            Map.entry("ttf", "font/ttf"),
            Map.entry("otf", "font/otf"),
            Map.entry("eot", "application/vnd.ms-fontobject")
    );

}
