package com.techoliver.notifications.adapters.out.email;

import com.techoliver.notifications.application.port.out.EmailSender;
import com.techoliver.notifications.domain.Notification;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Properties;

public class SmtpEmailSender implements EmailSender {

    /** Short enough for a whole batch to fail before the Lambda runs out of time. */
    private static final String TIMEOUT_MILLIS = "2000";

    private final Session session;
    private final String from;

    public SmtpEmailSender(String host, int port, String from) {
        var properties = new Properties();
        properties.put("mail.smtp.host", host);
        properties.put("mail.smtp.port", String.valueOf(port));
        properties.put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);
        properties.put("mail.smtp.timeout", TIMEOUT_MILLIS);
        properties.put("mail.smtp.writetimeout", TIMEOUT_MILLIS);
        this.session = Session.getInstance(properties);
        this.from = from;
    }

    @Override
    public void send(Notification notification) {
        try {
            var message = new MimeMessage(session);
            message.setFrom(new InternetAddress(from, "MyBank", StandardCharsets.UTF_8.name()));
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(notification.to(), true));
            message.setSubject(notification.subject(), StandardCharsets.UTF_8.name());
            message.setText(notification.body(), StandardCharsets.UTF_8.name());
            message.setSentDate(new Date());
            Transport.send(message);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new IllegalStateException("Could not send the e-mail", e);
        }
    }
}
