package com.supplytrace.modules.trace.application;

import com.google.zxing.*;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.*;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class QrCodeService {
  private final PublicTraceReadService traces;

  @Value("${app.trace.public-base-url}")
  private String baseUrl;

  public byte[] png(String token) {
    traces.requirePublished(token);
    try {
      var matrix =
          new QRCodeWriter()
              .encode(
                  baseUrl + token,
                  BarcodeFormat.QR_CODE,
                  360,
                  360,
                  Map.of(EncodeHintType.MARGIN, 2, EncodeHintType.CHARACTER_SET, "UTF-8"));
      var bytes = new ByteArrayOutputStream();
      MatrixToImageWriter.writeToStream(matrix, "PNG", bytes);
      return bytes.toByteArray();
    } catch (WriterException | IOException ex) {
      throw new IllegalStateException("Unable to generate QR image.", ex);
    }
  }
}
