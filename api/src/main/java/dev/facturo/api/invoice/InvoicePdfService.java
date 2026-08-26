package dev.facturo.api.invoice;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import dev.facturo.api.common.NotFoundException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
@RequiredArgsConstructor
public class InvoicePdfService {

	private static final DateTimeFormatter FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final InvoiceRepository invoices;
	private final TemplateEngine templateEngine;

	/** Ligne prête à afficher : les montants sont déjà formatés. */
	public record LineView(
			String description, String quantity, String unitPrice, String vatRate, String amount) {}

	public record VatLine(String rate, String base, String amount) {}

	@Transactional(readOnly = true)
	public byte[] render(Long id) {
		Invoice invoice =
				invoices.findByIdWithLines(id).orElseThrow(() -> NotFoundException.of("Facture", id));

		InvoiceTotals totals =
				InvoiceTotals.of(
						invoice.getLines().stream()
								.map(l -> new InvoiceTotals.Line(l.getQuantity(), l.getUnitPriceCents(), l.getVatRateBp()))
								.toList());

		List<LineView> lines =
				invoice.getLines().stream()
						.map(
								line ->
										new LineView(
												line.getDescription(),
												line.getQuantity().stripTrailingZeros().toPlainString(),
												euros(line.getUnitPriceCents()),
												percent(line.getVatRateBp()),
												euros(line.amountExclVatCents())))
						.toList();

		List<VatLine> vatLines =
				totals.vatByRate().entrySet().stream()
						.map(
								entry ->
										new VatLine(
												percent(entry.getKey()),
												euros(baseFor(invoice, entry.getKey())),
												euros(entry.getValue())))
						.toList();

		Context context = new Context(Locale.FRANCE);
		context.setVariables(
				Map.ofEntries(
						Map.entry("number", invoice.getNumber()),
						Map.entry("status", invoice.getStatus().name()),
						Map.entry("issueDate", invoice.getIssueDate().format(FR)),
						Map.entry("dueDate", invoice.getDueDate().format(FR)),
						Map.entry("client", invoice.getClient()),
						Map.entry("lines", lines),
						Map.entry("vatLines", vatLines),
						Map.entry("totalExclVat", euros(invoice.getTotalExclVatCents())),
						Map.entry("totalVat", euros(invoice.getTotalVatCents())),
						Map.entry("totalInclVat", euros(invoice.getTotalInclVatCents())),
						// Mention obligatoire sur une facture émise en France.
						Map.entry("draft", invoice.getStatus() == InvoiceStatus.DRAFT)));

		String html = templateEngine.process("invoice", context);

		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			PdfRendererBuilder builder = new PdfRendererBuilder();
			builder.useFastMode();
			builder.withHtmlContent(html, null);
			builder.toStream(out);
			builder.run();
			return out.toByteArray();
		} catch (IOException exception) {
			throw new IllegalStateException("Génération du PDF impossible.", exception);
		}
	}

	private long baseFor(Invoice invoice, int rateBp) {
		return invoice.getLines().stream()
				.filter(line -> line.getVatRateBp() == rateBp)
				.mapToLong(InvoiceLine::amountExclVatCents)
				.sum();
	}

	/**
	 * Le format monétaire français — séparateur de milliers, virgule décimale et
	 * symbole en fin — est fourni par la JDK. Le reconstruire à la main revient à
	 * réimplémenter des règles de typographie déjà normalisées.
	 *
	 * <p>NumberFormat n'est pas thread-safe : une instance par appel.
	 */
	private String euros(long cents) {
		return NumberFormat.getCurrencyInstance(Locale.FRANCE)
				.format(BigDecimal.valueOf(cents).movePointLeft(2));
	}

	private String percent(int basisPoints) {
		BigDecimal rate = BigDecimal.valueOf(basisPoints).movePointLeft(2).stripTrailingZeros();
		return rate.toPlainString().replace('.', ',') + " %";
	}
}
