# Maileroo Java SDK

[Maileroo](https://maileroo.com) is a robust email delivery platform designed for effortless sending of transactional
and marketing emails. This Java SDK provides a convenient client for working with the Maileroo
API, supporting basic email formats, templates, bulk sending,
scheduling, and more.

## Features

- Send basic HTML or plain text emails
- Use pre-defined templates with dynamic data
- Send up to 500 personalized emails in bulk
- Schedule emails for future delivery
- Manage scheduled emails (list & delete)
- Add tags, custom headers, and reference IDs
- Attach files from content, streams, or disk
- Support multiple recipients, CC, BCC, and Reply-To
- Enable or disable open and click tracking
- Built-in input validation and error handling

## Requirements

- Java 11 or higher
- Jackson (Databind) for JSON (added automatically via Maven/Gradle)

## Installation

### Maven

``` xml
<dependency>
  <groupId>com.maileroo</groupId>
  <artifactId>maileroo-java-sdk</artifactId>
  <version>1.0.0</version>
</dependency>
```

### Gradle

``` gradle
implementation 'com.maileroo:maileroo-java-sdk:1.0.0'
```

## Quick Start

``` java
import com.maileroo.*;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class Main {

    public static void main(String[] args) throws Exception {
    
        MailerooClient client = new MailerooClient("your-api-key", Duration.ofSeconds(30));

        Map<String,Object> email = new HashMap<>();
        email.put("from", new EmailAddress("sender@example.com", "Sender"));
        email.put("to", new EmailAddress("recipient@example.com", "Recipient"));
        email.put("subject", "Hello from Maileroo!");
        email.put("html", "<h1>Hello World!</h1><p>This is a test email.</p>");
        email.put("plain", "Hello World! This is a test email.");

        String refId = client.sendBasicEmail(email);
        System.out.println("Email sent with reference ID: " + refId);
        
    }
    
}
```

## Usage Examples

### 1. Basic Email with Attachments

``` java
Attachment pdf = Attachment.fromFile(
    Path.of("/path/to/report.pdf"), "application/pdf", false
);

Map<String,Object> email = new HashMap<>();
email.put("from", new EmailAddress("sender@example.com", "Your Company"));
email.put("to", new EmailAddress("john@example.com", "John Doe"));
email.put("subject", "Monthly Report");
email.put("html", "<h1>Monthly Report</h1><p>See attached.</p>");
email.put("plain", "Monthly Report - See attached.");
email.put("attachments", List.of(pdf));
email.put("tracking", true);

String refId = client.sendBasicEmail(email);
```

### 2. Template Email

``` java
Map<String,Object> email = new HashMap<>();
email.put("from", new EmailAddress("noreply@example.com", "Your App"));
email.put("to", new EmailAddress("user@example.com", "John Doe"));
email.put("subject", "Welcome!");
email.put("template_id", 123);
email.put("template_data", Map.of(
    "user_name", "John Doe",
    "activation_link", "https://example.com/activate/abc123"
));

String refId = client.sendTemplatedEmail(email);
```

### 3. Bulk Email Sending (HTML / Plain Text)

``` java
List<Map<String,Object>> messages = List.of(
    Map.of(
        "from", new EmailAddress("newsletter@example.com", "Newsletter"),
        "to", new EmailAddress("john@example.com", "John"),
        "template_data", Map.of("name", "John")
    ),
    Map.of(
        "from", new EmailAddress("newsletter@example.com", "Newsletter"),
        "to", new EmailAddress("jane@example.com", "Jane"),
        "template_data", Map.of("name", "Jane")
    )
);

Map<String,Object> bulk = new HashMap<>();
bulk.put("subject", "Newsletter");
bulk.put("html", "<h1>Hello {{name}}!</h1>");
bulk.put("plain", "Hello {{name}}!");
bulk.put("messages", messages);

List<String> refIds = client.sendBulkEmails(bulk);
```

### 4. Bulk Email Sending (Template ID)

``` java
List<Map<String,Object>> messages = List.of(
    Map.of(
        "from", new EmailAddress("newsletter@example.com", "Newsletter"),
        "to", new EmailAddress("john@example.com", "John"),
        "template_data", Map.of("name", "John")
    ),
    Map.of(
        "from", new EmailAddress("newsletter@example.com", "Newsletter"),
        "to", new EmailAddress("jane@example.com", "Jane"),
        "template_data", Map.of("name", "Jane")
    )
);

Map<String,Object> bulk = new HashMap<>();
bulk.put("subject", "Newsletter");
bulk.put("template_id", 456);
bulk.put("messages", messages);

List<String> refIds = client.sendBulkEmails(bulk);
```

### 5. Scheduling Emails

``` java
Map<String,Object> scheduled = new HashMap<>();
scheduled.put("from", new EmailAddress("scheduler@example.com", "Scheduler"));
scheduled.put("to", new EmailAddress("recipient@example.com", "Recipient"));
scheduled.put("subject", "Scheduled Email");
scheduled.put("plain", "This will be sent tomorrow.");
scheduled.put("tracking", true);
scheduled.put("reference_id", client.getReferenceId());

String scheduledAt = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
scheduled.put("scheduled_at", scheduledAt);

client.sendBasicEmail(scheduled);
```

### 6. Managing Scheduled Emails

``` java
JsonNode scheduledEmails = client.getScheduledEmails(1, 10);

if (scheduledEmails != null) {
    
    int page = scheduledEmails.get("page").asInt();
    int perPage = scheduledEmails.get("per_page").asInt();
    int totalCount = scheduledEmails.get("total_count").asInt();
    int totalPages = scheduledEmails.get("total_pages").asInt();

    JsonNode results = scheduledEmails.path("results");

    for (JsonNode email : results) {

        JsonNode from = email.get("from");
        String scheduledAt = email.get("scheduled_at").asText();
        List<String> recipients = email.get("recipients").findValuesAsText("address");
        String referenceId = email.get("reference_id").asText();

        OffsetDateTime scheduledDateTime = OffsetDateTime.parse(scheduledAt, DateTimeFormatter.ISO_OFFSET_DATE_TIME);

        System.out.println("From: " + from);
        System.out.println("Scheduled At: " + scheduledDateTime.atZoneSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        System.out.println("Recipients: " + String.join(", ", recipients));
        System.out.println("Reference ID: " + referenceId);
        System.out.println("Tags: " + email.get("tags").toString());
        System.out.println("Headers: " + email.get("headers").toString());

        System.out.println("--------------------------------------------------");

    }

} else {

    System.out.println("No scheduled emails found.");

}
```

### 7. Deleting a Scheduled Email

``` java
String referenceId = "your-reference-id";
boolean deleted = client.deleteScheduledEmail(referenceId);

if (deleted) {
    System.out.println("Scheduled email with reference ID " + referenceId + " deleted successfully.");
} else {
    System.out.println("Failed to delete scheduled email with reference ID " + referenceId + ".");
}
```

## API Reference

### `MailerooClient`

- `sendBasicEmail(Map<String,Object> data): String`
- `sendTemplatedEmail(Map<String,Object> data): String`
- `sendBulkEmails(Map<String,Object> data): List<String>`
- `deleteScheduledEmail(String referenceId): boolean`
- `getScheduledEmails(int page, int perPage): JsonNode`
- `getReferenceId(): String`

### `EmailAddress`

``` java
new EmailAddress(String address, String displayName);
```

``` java
new EmailAddress(String address);
```

### `Attachment`

- `Attachment.fromFile(Path path, String contentType, boolean inline)`
- `Attachment.fromContent(String fileName, String content, String contentType, boolean inline, boolean isBase64)`
- `Attachment.fromStream(String fileName, InputStream stream, String contentType, boolean inline)`

## Error Handling

All methods throw `RuntimeException` or `IllegalArgumentException` if input or responses are invalid.

``` java
try {
    client.sendBasicEmail(email);
} catch (Exception e) {
    e.printStackTrace();
}
```

## Documentation

See the [Maileroo API Documentation](https://maileroo.com/docs) for full endpoint details.

## License

This SDK is released under the MIT License.

## Support

For issues or feature requests, please open an issue on
the [GitHub repository](https://github.com/maileroo/maileroo-java-sdk) or
contact [Maileroo Support](https://maileroo.com/contact-form).
