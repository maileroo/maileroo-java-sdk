package com.maileroo;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

public final class MailerooClient {

    public static final String API_BASE_URL = "https://smtp.maileroo.com/api/v2/";
    public static final int MAX_ASSOCIATIVE_MAP_KEY_LENGTH = 128;
    public static final int MAX_ASSOCIATIVE_MAP_VALUE_LENGTH = 768;
    public static final int MAX_SUBJECT_LENGTH = 255;
    public static final int REFERENCE_ID_LENGTH = 24;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern HEX24 = Pattern.compile("^[0-9a-fA-F]{24}$");

    private final String apiKey;
    private final HttpClient http;
    private final Duration timeout;

    public MailerooClient(String apiKey, Duration timeout) {

        if (apiKey == null || apiKey.trim().isEmpty())
            throw new IllegalArgumentException("API key must be a non-empty string.");

        if (timeout == null || timeout.isZero() || timeout.isNegative())
            throw new IllegalArgumentException("Timeout must be positive.");

        this.apiKey = apiKey;
        this.timeout = timeout;

        this.http = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .version(HttpClient.Version.HTTP_2)
                .build();
    }

    public MailerooClient(String apiKey) {
        this(apiKey, Duration.ofSeconds(30));
    }

    public String getReferenceId() {

        byte[] bytes = new byte[REFERENCE_ID_LENGTH / 2];

        new SecureRandom().nextBytes(bytes);

        StringBuilder sb = new StringBuilder(REFERENCE_ID_LENGTH);

        for (byte b : bytes) sb.append(String.format("%02x", b));

        return sb.toString();

    }

    private String validateReferenceId(String ref) {

        if (ref == null) throw new IllegalArgumentException("reference_id must be a string.");

        if (!HEX24.matcher(ref).matches())
            throw new IllegalArgumentException("reference_id must be a 24-character hexadecimal string.");

        return ref;

    }

    private void validateAssociativeMap(Map<String, Object> map, String label) {

        for (var e : map.entrySet()) {

            String k = e.getKey();
            Object v = e.getValue();

            if (k == null || k.isEmpty() || !isAcceptableTagOrHeaderValue(v))
                throw new IllegalArgumentException(label + " must be an associative map with string keys and scalar values.");

            if (k.length() > MAX_ASSOCIATIVE_MAP_KEY_LENGTH || String.valueOf(v).length() > MAX_ASSOCIATIVE_MAP_VALUE_LENGTH)
                throw new IllegalArgumentException(label + " key/value exceeds length limits.");

        }

    }

    private boolean isAcceptableTagOrHeaderValue(Object v) {
        return v instanceof String || v instanceof Number || v instanceof Boolean;
    }

    private EmailAddress normalizeEmailField(Object o) {

        if (o instanceof EmailAddress) return (EmailAddress) o;

        throw new IllegalArgumentException("Email field must be an instance of EmailAddress.");

    }

    private Object normalizeEmailFieldOrArray(Object o) {

        if (o == null) return null;

        if (o instanceof List<?> list) {
            List<EmailAddress> out = new ArrayList<>(list.size());
            for (Object it : list) out.add(normalizeEmailField(it));
            return out;
        }

        return normalizeEmailField(o);

    }

    private Object getEmailArrays(Object emailList) {

        if (emailList == null) return null;

        if (emailList instanceof List<?> lst) {

            List<Map<String, Object>> arr = new ArrayList<>();
            for (Object o : lst) arr.add(((EmailAddress) o).toMap());

            return arr;

        } else {

            return ((EmailAddress) emailList).toMap();

        }

    }

    private Map<String, Object> getParsedEmailItems(Map<String, Object> data) {

        if (!data.containsKey("from") || !data.containsKey("to")) {
            throw new IllegalArgumentException("Field from and to are required.");
        }

        data.put("from", normalizeEmailField(data.get("from")));
        data.put("to", normalizeEmailFieldOrArray(data.get("to")));

        for (String opt : List.of("cc", "bcc", "reply_to")) {
            if (data.containsKey(opt)) data.put(opt, normalizeEmailFieldOrArray(data.get(opt)));
        }

        Map<String, Object> resp = new HashMap<>();

        resp.put("from", getEmailArrays(data.get("from")));
        resp.put("to", getEmailArrays(data.get("to")));
        resp.put("cc", getEmailArrays(data.get("cc")));
        resp.put("bcc", getEmailArrays(data.get("bcc")));
        resp.put("reply_to", getEmailArrays(data.get("reply_to")));

        return resp;

    }

    private Map<String, Object> buildBasePayload(Map<String, Object> data) {

        Map<String, Object> payload = getParsedEmailItems(data);

        Object subj = data.get("subject");

        if (!(subj instanceof String s) || s.isBlank() || s.length() > MAX_SUBJECT_LENGTH)
            throw new IllegalArgumentException("Subject must be a non-empty string with a maximum length of " + MAX_SUBJECT_LENGTH + " characters.");

        payload.put("subject", subj);

        if (data.containsKey("tracking")) {
            if (!(data.get("tracking") instanceof Boolean))
                throw new IllegalArgumentException("Tracking must be a boolean value.");
            payload.put("tracking", data.get("tracking"));
        }

        if (data.containsKey("tags")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> tags = (Map<String, Object>) data.get("tags");
            validateAssociativeMap(tags, "tags");
            payload.put("tags", tags);
        }

        if (data.containsKey("headers")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> headers = (Map<String, Object>) data.get("headers");
            validateAssociativeMap(headers, "headers");
            payload.put("headers", headers);
        }

        if (data.containsKey("attachments")) {

            Object atts = data.get("attachments");

            if (!(atts instanceof List<?>))
                throw new IllegalArgumentException("attachments must be a List<Attachment>.");

            List<Map<String, Object>> arr = new ArrayList<>();

            for (Object a : (List<?>) atts) {

                if (!(a instanceof Attachment))
                    throw new IllegalArgumentException("Each attachment must be an instance of Attachment.");

                arr.add(((Attachment) a).toMap());

            }

            payload.put("attachments", arr);

        }

        if (data.containsKey("scheduled_at") && data.get("scheduled_at") instanceof String)
            payload.put("scheduled_at", data.get("scheduled_at"));

        if (data.containsKey("reference_id"))
            payload.put("reference_id", validateReferenceId(String.valueOf(data.get("reference_id"))));
        else
            payload.put("reference_id", getReferenceId());

        return payload;

    }

    public String sendBasicEmail(Map<String, Object> data) throws Exception {

        Map<String, Object> payload = buildBasePayload(data);

        if (!data.containsKey("html") && !data.containsKey("plain"))
            throw new IllegalArgumentException("Either html or plain body is required.");

        payload.put("html", data.getOrDefault("html", null));
        payload.put("plain", data.getOrDefault("plain", null));

        JsonNode resp = sendRequest("POST", "emails", payload);

        if (resp.path("success").asBoolean(false))
            return resp.path("data").path("reference_id").asText();

        throw new RuntimeException("The API returned an error: " + resp.path("message").asText("Unknown"));

    }

    public String sendTemplatedEmail(Map<String, Object> data) throws Exception {

        Map<String, Object> payload = buildBasePayload(data);
        Object tid = data.get("template_id");

        if (!(tid instanceof Number || tid instanceof String))
            throw new IllegalArgumentException("template_id must be an integer or a string.");

        payload.put("template_id", Integer.parseInt(String.valueOf(tid)));

        if (data.containsKey("template_data")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> td = (Map<String, Object>) data.get("template_data");
            payload.put("template_data", td == null ? Map.of() : td);
        }

        JsonNode resp = sendRequest("POST", "emails/template", payload);

        if (resp.path("success").asBoolean(false))
            return resp.path("data").path("reference_id").asText();

        throw new RuntimeException("The API returned an error: " + resp.path("message").asText("Unknown"));

    }

    public List<String> sendBulkEmails(Map<String, Object> data) throws Exception {

        Object subj = data.get("subject");

        if (!(subj instanceof String s) || s.isBlank() || s.length() > MAX_SUBJECT_LENGTH)
            throw new IllegalArgumentException("Subject must be a non-empty string with a maximum length of " + MAX_SUBJECT_LENGTH + " characters.");

        boolean hasHtml = data.get("html") instanceof String;
        boolean hasPlain = data.get("plain") instanceof String;
        boolean hasTemplate = (data.get("template_id") instanceof Number) || (data.get("template_id") instanceof String);

        if ((!hasHtml && !hasPlain) && !hasTemplate)
            throw new IllegalArgumentException("You must provide either html, plain, or template_id.");

        if (hasTemplate && (hasHtml || hasPlain))
            throw new IllegalArgumentException("template_id cannot be combined with html or plain.");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> messages = (List<Map<String, Object>>) data.get("messages");

        if (messages == null || messages.isEmpty())
            throw new IllegalArgumentException("messages must be a non-empty list.");

        if (messages.size() > 500)
            throw new IllegalArgumentException("messages cannot contain more than 500 items.");

        Map<String, Object> payload = new HashMap<>();

        payload.put("subject", subj);

        if (hasHtml) payload.put("html", data.get("html"));
        if (hasPlain) payload.put("plain", data.get("plain"));
        if (hasTemplate) payload.put("template_id", Integer.parseInt(String.valueOf(data.get("template_id"))));

        if (data.containsKey("tracking")) {

            if (!(data.get("tracking") instanceof Boolean))
                throw new IllegalArgumentException("Tracking must be a boolean.");

            payload.put("tracking", data.get("tracking"));

        }

        if (data.containsKey("tags")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> tags = (Map<String, Object>) data.get("tags");
            validateAssociativeMap(tags, "tags");
            payload.put("tags", tags);
        }

        if (data.containsKey("headers")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> headers = (Map<String, Object>) data.get("headers");
            validateAssociativeMap(headers, "headers");
            payload.put("headers", headers);
        }

        if (data.containsKey("attachments")) {

            Object atts = data.get("attachments");

            if (!(atts instanceof List<?>))
                throw new IllegalArgumentException("attachments must be a List<Attachment>.");

            List<Map<String, Object>> arr = new ArrayList<>();

            for (Object a : (List<?>) atts) {

                if (!(a instanceof Attachment))
                    throw new IllegalArgumentException("Each attachment must be an instance of Attachment.");

                arr.add(((Attachment) a).toMap());

            }

            payload.put("attachments", arr);

        }

        payload.put("messages", normalizeBulkMessages(messages));

        JsonNode resp = sendRequest("POST", "emails/bulk", payload);

        if (resp.path("success").asBoolean(false)) {

            return MAPPER.convertValue(resp.path("data").path("reference_ids"), new TypeReference<>() {
            });

        }

        throw new RuntimeException("The API returned an error: " + resp.path("message").asText("Unknown"));

    }

    private List<Map<String, Object>> normalizeBulkMessages(List<Map<String, Object>> messages) {

        List<Map<String, Object>> normalized = new ArrayList<>();

        int idx = 0;

        for (Map<String, Object> msg : messages) {

            if (msg == null)
                throw new IllegalArgumentException("Each message must be a map (message index " + idx + ").");

            if (!msg.containsKey("from") || !msg.containsKey("to"))
                throw new IllegalArgumentException("Each message must include 'from' and 'to' (message index " + idx + ").");

            Object from = normalizeEmailField(msg.get("from"));
            Object to = normalizeEmailFieldOrArray(msg.get("to"));
            Object cc = normalizeEmailFieldOrArray(msg.get("cc"));
            Object bcc = normalizeEmailFieldOrArray(msg.get("bcc"));
            Object reply = normalizeEmailFieldOrArray(msg.get("reply_to"));

            Map<String, Object> item = new HashMap<>();

            item.put("from", getEmailArrays(from));
            item.put("to", getEmailArrays(to));
            item.put("cc", getEmailArrays(cc));
            item.put("bcc", getEmailArrays(bcc));
            item.put("reply_to", getEmailArrays(reply));

            Object rid = msg.get("reference_id");
            item.put("reference_id", rid == null ? getReferenceId() : validateReferenceId(String.valueOf(rid)));

            if (msg.containsKey("template_data")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> td = (Map<String, Object>) msg.get("template_data");
                item.put("template_data", td == null ? Map.of() : td);
            }

            normalized.add(item);

            idx++;

        }

        return normalized;

    }

    public boolean deleteScheduledEmail(String referenceId) throws Exception {

        JsonNode resp = sendRequest("DELETE", "emails/scheduled/" + validateReferenceId(referenceId), null);

        System.out.println("Response: " + resp.toPrettyString());

        if (resp.path("success").asBoolean(false)) return true;

        throw new RuntimeException("The API returned an error: " + resp.path("message").asText("Unknown"));

    }

    public JsonNode getScheduledEmails(int page, int perPage) throws Exception {

        if (page < 1) throw new IllegalArgumentException("page must be >= 1.");
        if (perPage < 1) throw new IllegalArgumentException("per_page must be >= 1.");
        if (perPage > 100) throw new IllegalArgumentException("per_page cannot be greater than 100.");

        Map<String, Object> q = Map.of("page", page, "per_page", perPage);

        JsonNode resp = sendRequest("GET", "emails/scheduled", q);

        if (resp.path("success").asBoolean(false) && resp.has("data")) return resp.path("data");

        throw new RuntimeException("The API returned an error: " + resp.path("message").asText("Unknown"));

    }

    private JsonNode sendRequest(String method, String endpoint, Object data) throws Exception {

        String url = API_BASE_URL + endpoint.replaceFirst("^/+", "");
        HttpRequest.Builder b = HttpRequest.newBuilder();

        if ("GET".equalsIgnoreCase(method) && data instanceof Map<?, ?> map && !map.isEmpty()) {
            String qs = buildQueryString(map);
            url += (url.contains("?") ? "&" : "?") + qs;
        }

        b.uri(URI.create(url))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("User-Agent", "maileroo-java-sdk/1.0")
                .header("Authorization", "Bearer " + apiKey);

        if ("GET".equalsIgnoreCase(method)) {
            b.GET();
        } else if ("DELETE".equalsIgnoreCase(method)) {
            b.DELETE();
        } else {
            String body = (data == null) ? "" : MAPPER.writeValueAsString(data);
            b.method(method.toUpperCase(Locale.ROOT), HttpRequest.BodyPublishers.ofString(body));
        }

        HttpResponse<String> resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        String raw = resp.body();

        JsonNode decoded;

        try {
            decoded = MAPPER.readTree(raw);
        } catch (Exception e) {
            throw new RuntimeException("The API response is not valid JSON: " + e.getMessage());
        }

        if (!decoded.has("success") || !decoded.get("success").isBoolean())
            throw new RuntimeException("The API response is missing the \"success\" field.");

        if (!decoded.has("message") || decoded.get("message").isNull())
            ((com.fasterxml.jackson.databind.node.ObjectNode) decoded).put("message", "Unknown");

        return decoded;

    }

    private static String buildQueryString(Map<?, ?> params) {

        StringBuilder sb = new StringBuilder();

        for (var e : params.entrySet()) {

            if (!sb.isEmpty()) sb.append('&');

            sb.append(URLEncoder.encode(String.valueOf(e.getKey()), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(String.valueOf(e.getValue()), StandardCharsets.UTF_8));

        }

        return sb.toString();

    }

}
