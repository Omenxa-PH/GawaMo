package com.omnexa.gawamo.messaging.internal;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
class LocalMailbox {
    private final String origin;
    private final Path directory;
    private final boolean noticesEnabled;

    LocalMailbox(Environment env) {
        origin=env.getRequiredProperty("app.public-base-url");
        String path=env.getProperty("APP_LOCAL_MAIL_DIR","");
        directory="local".equals(env.getProperty("app.env")) && !path.isBlank()?Path.of(path):null;
        noticesEnabled=env.getProperty("app.outbox.enabled",Boolean.class,true);
    }

    boolean configured() { return directory!=null; }
    boolean noticesEnabled() { return noticesEnabled; }

    void capture(String deliveryId, String recipient, String subject, String relativeLink) throws IOException {
        if (directory==null || !deliveryId.matches("[a-f0-9-]{36,73}") || recipient.contains("\n") || recipient.contains("\r"))
            throw new IOException("Invalid local delivery");
        var permissions=PosixFilePermissions.fromString("rwx------");
        Files.createDirectories(directory,PosixFilePermissions.asFileAttribute(permissions));
        if (Files.isSymbolicLink(directory) || !Files.getPosixFilePermissions(directory).equals(permissions))
            throw new IOException("Unsafe mailbox permissions");
        Path output=directory.resolve(deliveryId+".eml");
        if (Files.isRegularFile(output,LinkOption.NOFOLLOW_LINKS)) return;
        Path temporary=Files.createTempFile(directory,"delivery-",".tmp",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        try {
            Files.writeString(temporary,"To: "+recipient+"\nSubject: "+subject+"\n\n"+origin+relativeLink+"\n");
            try {
                Files.createLink(output,temporary);
            } catch (FileAlreadyExistsException exists) {
                if (!Files.isRegularFile(output,LinkOption.NOFOLLOW_LINKS)) throw exists;
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}