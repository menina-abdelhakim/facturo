package dev.facturo.api.invoice;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class InvoiceDtos {

	private InvoiceDtos() {}

	public record LineRequest(
			@NotBlank(message = "La description est obligatoire.") @Size(max = 255) String description,
			@NotNull @DecimalMin(value = "0.001", message = "La quantité doit être positive.")
					BigDecimal quantity,
			@NotNull @PositiveOrZero(message = "Le prix unitaire ne peut pas être négatif.")
					Long unitPriceCents,
			@NotNull @Min(0) @Max(value = 10_000, message = "Le taux de TVA ne peut pas dépasser 100 %.")
					Integer vatRateBp) {}

	public record CreateRequest(
			@NotNull(message = "Le client est obligatoire.") Long clientId,
			@NotNull LocalDate issueDate,
			@NotNull LocalDate dueDate,
			@NotEmpty(message = "Une facture doit comporter au moins une ligne.")
					List<@Valid LineRequest> lines) {}

	public record StatusRequest(@NotNull InvoiceStatus status) {}

	public record LineResponse(
			Long id,
			int lineOrder,
			String description,
			BigDecimal quantity,
			long unitPriceCents,
			int vatRateBp,
			long amountExclVatCents) {

		static LineResponse from(InvoiceLine line) {
			return new LineResponse(
					line.getId(),
					line.getLineOrder(),
					line.getDescription(),
					line.getQuantity(),
					line.getUnitPriceCents(),
					line.getVatRateBp(),
					line.amountExclVatCents());
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Response(
			Long id,
			String number,
			Long clientId,
			String clientName,
			InvoiceStatus status,
			LocalDate issueDate,
			LocalDate dueDate,
			boolean late,
			long totalExclVatCents,
			long totalVatCents,
			long totalInclVatCents,
			Map<Integer, Long> vatByRate,
			List<LineResponse> lines) {

		/** Vue liste : sans les lignes, pour ne pas charger toute la facture. */
		static Response summary(Invoice invoice, LocalDate today) {
			return new Response(
					invoice.getId(),
					invoice.getNumber(),
					invoice.getClient().getId(),
					invoice.getClient().getName(),
					invoice.getStatus(),
					invoice.getIssueDate(),
					invoice.getDueDate(),
					invoice.isLate(today),
					invoice.getTotalExclVatCents(),
					invoice.getTotalVatCents(),
					invoice.getTotalInclVatCents(),
					null,
					null);
		}

		static Response detail(Invoice invoice, LocalDate today) {
			InvoiceTotals totals =
					InvoiceTotals.of(
							invoice.getLines().stream()
									.map(l -> new InvoiceTotals.Line(l.getQuantity(), l.getUnitPriceCents(), l.getVatRateBp()))
									.toList());

			return new Response(
					invoice.getId(),
					invoice.getNumber(),
					invoice.getClient().getId(),
					invoice.getClient().getName(),
					invoice.getStatus(),
					invoice.getIssueDate(),
					invoice.getDueDate(),
					invoice.isLate(today),
					invoice.getTotalExclVatCents(),
					invoice.getTotalVatCents(),
					invoice.getTotalInclVatCents(),
					totals.vatByRate(),
					invoice.getLines().stream().map(LineResponse::from).toList());
		}
	}
}
