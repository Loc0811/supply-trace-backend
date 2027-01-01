package com.supplytrace.modules.identity.application;

import com.supplytrace.config.MailProperties;
import jakarta.annotation.PreDestroy;
import jakarta.mail.MessagingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ThreadPoolExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

@Service
@RequiredArgsConstructor
@Slf4j
@EnableConfigurationProperties(MailProperties.class)
public class AccountEmailService {
  private final ObjectProvider<JavaMailSender> senders;
  private final MailProperties properties;
  private final ThreadPoolTaskExecutor executor = createExecutor();

  public void send(String purpose, UUID userId, String email, String fullName, String rawToken) {
    if (!properties.enabled() || !StringUtils.hasText(properties.from())) return;
    try {
      executor.execute(() -> deliver(purpose, userId, email, fullName, rawToken));
    } catch (TaskRejectedException ex) {
      // Never run SMTP on the HTTP thread when the bounded queue is full or shutting down.
      log.warn("Account email queue unavailable purpose={} userId={}", purpose, userId);
    }
  }

  private void deliver(String purpose, UUID userId, String email, String fullName, String rawToken) {
    JavaMailSender sender = senders.getIfAvailable();
    if (sender == null) return;
    Content content =
        switch (purpose) {
          case "EMAIL_VERIFICATION" ->
              new Content("/verify-email", "Xác minh email", "Xác minh email", "24 giờ");
          case "PASSWORD_RESET" ->
              new Content("/reset-password", "Đặt lại mật khẩu", "Đặt lại mật khẩu", "30 phút");
          default -> null;
        };
    if (content == null) return;

    String link =
        properties.frontendBaseUrl()
            + content.route()
            + "?token="
            + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    String name = StringUtils.hasText(fullName) ? fullName : "bạn";
    String safeName = HtmlUtils.htmlEscape(name);
    String safeLink = HtmlUtils.htmlEscape(link);
    String plain =
        "Xin chào "
            + name
            + ",\n\n"
            + content.action()
            + " tại Supply Trace: "
            + link
            + "\n\nLiên kết có hiệu lực trong "
            + content.validity()
            + " và chỉ được sử dụng một lần."
            + "\nNếu bạn không yêu cầu thao tác này, hãy bỏ qua email.\n\nSupply Trace";
    String html =
        """
        <!doctype html>
        <html lang="vi"><head><meta charset="UTF-8"></head>
        <body style="margin:0;padding:24px;background:#f3f6f4;font-family:Arial,sans-serif;color:#18352a">
          <main style="max-width:560px;margin:auto;padding:32px;background:#fff;border-radius:12px">
            <p style="font-weight:bold;color:#16724b">SUPPLY TRACE</p>
            <h1 style="font-size:24px">%s</h1>
            <p>Xin chào %s,</p>
            <p>Bạn vừa yêu cầu thao tác trên tài khoản Supply Trace.</p>
            <p style="margin:28px 0"><a href="%s"
              style="display:inline-block;background:#16724b;color:#fff;padding:14px 24px;border-radius:8px;text-decoration:none">%s</a></p>
            <p>Liên kết có hiệu lực trong <strong>%s</strong> và chỉ được sử dụng một lần.</p>
            <p>Nếu nút không hoạt động, hãy mở liên kết sau:</p>
            <p style="word-break:break-all"><a href="%s">%s</a></p>
            <p style="font-size:13px;color:#54675e">Nếu bạn không yêu cầu thao tác này, hãy bỏ qua email này.</p>
          </main>
        </body></html>
        """
            .formatted(
                content.subject(),
                safeName,
                safeLink,
                content.action(),
                content.validity(),
                safeLink,
                safeLink);
    try {
      var message =
          new MimeMessageHelper(sender.createMimeMessage(), true, StandardCharsets.UTF_8.name());
      message.setFrom(properties.from());
      message.setTo(email);
      message.setSubject(content.subject() + " — Supply Trace");
      message.setText(plain, html);
      sender.send(message.getMimeMessage());
    } catch (MailException | MessagingException ex) {
      // Mail exceptions can include the MIME body; do not log the exception, token or URL.
      log.warn("Account email delivery failed purpose={} userId={}", purpose, userId);
    }
  }

  private static ThreadPoolTaskExecutor createExecutor() {
    var executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(2);
    executor.setMaxPoolSize(4);
    executor.setQueueCapacity(100);
    executor.setThreadNamePrefix("account-mail-");
    executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
    executor.setWaitForTasksToCompleteOnShutdown(false);
    executor.setAwaitTerminationSeconds(10);
    executor.initialize();
    return executor;
  }

  @PreDestroy
  public void shutdown() {
    executor.shutdown();
  }

  private record Content(String route, String subject, String action, String validity) {}
}
