package com.zhaofeng.einvoice.core.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.Test;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

class QrSupportTest {

    @Test
    void shouldDecodePdfQrFromEmbeddedImageBeforePageRenderingFallback() throws Exception {
        String payloadPrefix = "01,32,,23442000000000130159,113.00,20240106,,";
        String payload = payloadPrefix + QrSupport.computePayloadPrefixCrc(payloadPrefix);

        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            // 这里构造典型的内嵌二维码图片 PDF，回归新的快速路径。
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.drawImage(LosslessFactory.createFromImage(document, buildQrImage(payload)), 20, 650, 110, 110);
            }

            assertThat(QrSupport.tryDecodePdfQr(document)).isEqualTo(payload);
        }
    }

    private BufferedImage buildQrImage(String qrPayload) throws WriterException {
        BitMatrix bitMatrix = new QRCodeWriter().encode(qrPayload, BarcodeFormat.QR_CODE, 160, 160);
        return MatrixToImageWriter.toBufferedImage(bitMatrix);
    }
}
