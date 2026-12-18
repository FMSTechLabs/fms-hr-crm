package com.fms.hr_crm.platform.billing;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;

import static com.fms.hr_crm.platform.billing.SubscriptionViews.date;

/** Draws an invoice as a one-page PDF from what is stored on the invoice. Amounts use the currency code. */
@Component
@Slf4j
public class InvoicePdfRenderer {

    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20);
    private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

    public byte[] render(Invoice invoice) {
        var out = new ByteArrayOutputStream();
        var document = new Document(PageSize.A4, 48, 48, 48, 48);
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph(invoice.getStatus() == InvoiceStatus.PAID ? "Invoice (paid)" : "Invoice", TITLE));
            document.add(new Paragraph(" "));

            var head = new PdfPTable(2);
            head.setWidthPercentage(100);
            head.addCell(block("From", lines(invoice.getSellerName(), invoice.getSellerAddress(),
                    invoice.getSellerTaxId() == null ? null : "Tax id: " + invoice.getSellerTaxId())));
            head.addCell(block("Invoice", lines("Number: " + invoice.getNumber(), "Issued: " + date(invoice.getIssuedAt()),
                    invoice.getDueAt() == null ? null : "Due: " + date(invoice.getDueAt()),
                    invoice.getPaidAt() == null ? null : "Paid: " + date(invoice.getPaidAt()),
                    "Status: " + invoice.getStatus().name().replace('_', ' ').toLowerCase())));
            head.addCell(block("Bill to", lines(invoice.getCustomerName(), invoice.getCustomerEmail(),
                    invoice.getCustomerCountry())));
            head.addCell(block("Period", lines(invoice.getPeriodStart() == null
                    ? "Starts when paid (" + invoice.getBillingCycle().name().toLowerCase() + ")"
                    : date(invoice.getPeriodStart()) + " to " + date(invoice.getPeriodEnd()))));
            document.add(head);
            document.add(new Paragraph(" "));

            var lines = new PdfPTable(new float[]{4, 1.5f});
            lines.setWidthPercentage(100);
            lines.addCell(header("Description"));
            lines.addCell(header("Amount"));
            row(lines, invoice.getPlanName() + " plan, " + invoice.getBillingCycle().name().toLowerCase(), invoice.getSubtotal(), invoice, NORMAL);
            if (invoice.getDiscount().signum() > 0) {
                row(lines, "Discount" + (invoice.getDiscountReason() == null ? "" : " (" + invoice.getDiscountReason() + ")"),
                        invoice.getDiscount().negate(), invoice, NORMAL);
            }
            if (invoice.getTaxName() != null) {
                row(lines, invoice.getTaxName() + " " + invoice.getTaxRate().stripTrailingZeros().toPlainString() + "%",
                        invoice.getTaxAmount(), invoice, NORMAL);
            }
            row(lines, "Total", invoice.getTotal(), invoice, BOLD);
            document.add(lines);
            document.add(new Paragraph(" "));
            document.add(new Paragraph("Prices exclude tax; tax is charged by the customer's country.", SMALL));
            document.close();
        } catch (DocumentException e) {
            log.error("Could not draw invoice {}: {}", invoice.getNumber(), e.getMessage());
            throw new IllegalStateException("Could not create the invoice PDF", e);
        }
        return out.toByteArray();
    }

    private static String lines(String... values) {
        var b = new StringBuilder();
        for (var v : values) {
            if (v != null && !v.isBlank()) {
                b.append(b.isEmpty() ? "" : "\n").append(v);
            }
        }
        return b.toString();
    }

    private static PdfPCell block(String title, String body) {
        var cell = new PdfPCell();
        cell.setBorder(PdfPCell.NO_BORDER);
        cell.setPaddingBottom(10);
        cell.addElement(new Paragraph(title, BOLD));
        cell.addElement(new Paragraph(body.isEmpty() ? "-" : body, NORMAL));
        return cell;
    }

    private static PdfPCell header(String text) {
        var cell = new PdfPCell(new Phrase(text, BOLD));
        cell.setBackgroundColor(new Color(241, 245, 249));
        cell.setPadding(6);
        return cell;
    }

    private static void row(PdfPTable table, String label, BigDecimal amount, Invoice invoice, Font font) {
        var left = new PdfPCell(new Phrase(label, font));
        left.setPadding(6);
        table.addCell(left);
        var right = new PdfPCell(new Phrase(invoice.getCurrency() + " " + amount.toPlainString(), font));
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        right.setPadding(6);
        table.addCell(right);
    }
}
