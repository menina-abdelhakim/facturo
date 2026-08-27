package dev.facturo.api;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FeaturesTest {

	@Autowired MockMvc mvc;
	@Autowired ObjectMapper json;
	@Autowired JdbcTemplate jdbc;

	private String auth;

	@BeforeEach
	void setUp() throws Exception {
		jdbc.execute("TRUNCATE invoice_line, invoice, client, invoice_sequence RESTART IDENTITY CASCADE");
		MvcResult login =
				mvc.perform(
								post("/api/auth/login")
										.contentType(MediaType.APPLICATION_JSON)
										.content("""
												{"email": "admin@facturo.dev", "password": "demo1234"}
												"""))
						.andReturn();
		auth = "Bearer " + json.readTree(login.getResponse().getContentAsString()).get("token").asText();
	}

	private long client(String name) throws Exception {
		MvcResult result =
				mvc.perform(
								post("/api/clients")
										.header(HttpHeaders.AUTHORIZATION, auth)
										.contentType(MediaType.APPLICATION_JSON)
										.content("{\"name\": \"%s\"}".formatted(name)))
						.andExpect(status().isCreated())
						.andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	/** Crée une facture, éventuellement datée dans le passé pour simuler un retard. */
	private long invoice(long clientId, LocalDate issue, LocalDate due, long unitPriceCents)
			throws Exception {
		MvcResult result =
				mvc.perform(
								post("/api/invoices")
										.header(HttpHeaders.AUTHORIZATION, auth)
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												"""
												{"clientId": %d, "issueDate": "%s", "dueDate": "%s",
												 "lines": [{"description": "Prestation", "quantity": 1,
												            "unitPriceCents": %d, "vatRateBp": 2000}]}
												""".formatted(clientId, issue, due, unitPriceCents)))
						.andExpect(status().isCreated())
						.andReturn();
		return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	private void move(long invoiceId, String status) throws Exception {
		mvc.perform(
						patch("/api/invoices/" + invoiceId + "/status")
								.header(HttpHeaders.AUTHORIZATION, auth)
								.contentType(MediaType.APPLICATION_JSON)
								.content("{\"status\": \"%s\"}".formatted(status)))
				.andExpect(status().isOk());
	}

	@Nested
	@DisplayName("tableau de bord")
	class Dashboard {

		@Test
		void ignores_drafts_and_cancellations_in_the_revenue() throws Exception {
			long c = client("Client A");
			LocalDate today = LocalDate.now();

			invoice(c, today, today.plusDays(30), 100_000); // brouillon : ignoré
			long sent = invoice(c, today, today.plusDays(30), 100_000);
			move(sent, "SENT");
			long cancelled = invoice(c, today, today.plusDays(30), 100_000);
			move(cancelled, "CANCELLED");

			mvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(status().isOk())
					// Seule la facture envoyée compte : 1 000,00 € HT => 1 200,00 € TTC
					.andExpect(jsonPath("$.invoicedCents").value(120_000))
					.andExpect(jsonPath("$.outstandingCents").value(120_000))
					.andExpect(jsonPath("$.paidCents").value(0));
		}

		@Test
		void counts_paid_separately_from_outstanding() throws Exception {
			long c = client("Client B");
			LocalDate today = LocalDate.now();

			long paid = invoice(c, today, today.plusDays(30), 50_000);
			move(paid, "SENT");
			move(paid, "PAID");

			long open = invoice(c, today, today.plusDays(30), 25_000);
			move(open, "SENT");

			mvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$.paidCents").value(60_000))
					.andExpect(jsonPath("$.outstandingCents").value(30_000))
					.andExpect(jsonPath("$.invoicedCents").value(90_000));
		}

		@Test
		void detects_overdue_invoices_and_sorts_them_by_lateness() throws Exception {
			long c = client("Client C");
			LocalDate today = LocalDate.now();

			long veryLate = invoice(c, today.minusDays(60), today.minusDays(30), 10_000);
			move(veryLate, "SENT");
			long slightlyLate = invoice(c, today.minusDays(20), today.minusDays(5), 20_000);
			move(slightlyLate, "SENT");
			long notDue = invoice(c, today, today.plusDays(30), 30_000);
			move(notDue, "SENT");

			mvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$.overdueCount").value(2))
					// 120,00 + 240,00 TTC
					.andExpect(jsonPath("$.overdueCents").value(36_000))
					// Le plus en retard en tête : c'est l'ordre des relances.
					.andExpect(jsonPath("$.overdueInvoices[0].daysLate").value(30))
					.andExpect(jsonPath("$.overdueInvoices[1].daysLate").value(5));
		}

		@Test
		void a_paid_invoice_is_never_overdue() throws Exception {
			long c = client("Client D");
			LocalDate today = LocalDate.now();
			long id = invoice(c, today.minusDays(60), today.minusDays(30), 10_000);
			move(id, "SENT");
			move(id, "PAID");

			mvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$.overdueCount").value(0))
					.andExpect(jsonPath("$.overdueCents").value(0));
		}

		@Test
		void always_returns_six_months_even_when_empty() throws Exception {
			mvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, auth))
					// Un histogramme qui saute les mois vides raconterait une régularité fausse.
					.andExpect(jsonPath("$.monthlyRevenue", hasSize(6)))
					.andExpect(jsonPath("$.monthlyRevenue[0].invoicedCents").value(0));
		}
	}

	@Nested
	@DisplayName("filtres et recherche")
	class Filtering {

		@Test
		void lists_everything_when_no_criterion_is_given() throws Exception {
			// Ce cas envoie les trois paramètres à null. Sans typage explicite du
			// terme de recherche, PostgreSQL le reçoit en bytea et lower() échoue.
			// Le test doit rester en tête : il ne doit dépendre d'aucune requête
			// antérieure ayant réchauffé le cache de plans.
			long c = client("Client sans filtre");
			LocalDate today = LocalDate.now();
			invoice(c, today, today.plusDays(30), 10_000);

			mvc.perform(get("/api/invoices").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$", hasSize(1)));
		}

		@Test
		void an_empty_search_term_is_treated_as_no_search() throws Exception {
			long c = client("Client E2");
			LocalDate today = LocalDate.now();
			invoice(c, today, today.plusDays(30), 10_000);

			// .param() plutôt qu'un %20 dans l'URL : MockMvc ne décode pas la chaîne
			// de requête comme le ferait une vraie requête HTTP, et le test
			// vérifierait alors un terme littéral « %20 ».
			mvc.perform(get("/api/invoices").param("q", "").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(1)));
			mvc.perform(get("/api/invoices").param("q", "   ").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(1)));
		}

		@Test
		void filters_by_status() throws Exception {
			long c = client("Client E");
			LocalDate today = LocalDate.now();
			invoice(c, today, today.plusDays(30), 10_000);
			long sent = invoice(c, today, today.plusDays(30), 20_000);
			move(sent, "SENT");

			mvc.perform(get("/api/invoices?status=DRAFT").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(1)))
					.andExpect(jsonPath("$[0].status").value("DRAFT"));
		}

		@Test
		void filters_by_client() throws Exception {
			long a = client("Alpha");
			long b = client("Beta");
			LocalDate today = LocalDate.now();
			invoice(a, today, today.plusDays(30), 10_000);
			invoice(b, today, today.plusDays(30), 10_000);
			invoice(b, today, today.plusDays(30), 10_000);

			mvc.perform(get("/api/invoices?clientId=" + b).header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(2)))
					.andExpect(jsonPath("$[0].clientName").value("Beta"));
		}

		@Test
		void searches_by_client_name_ignoring_case() throws Exception {
			long a = client("Boulangerie Martin");
			long b = client("Garage Dupont");
			LocalDate today = LocalDate.now();
			invoice(a, today, today.plusDays(30), 10_000);
			invoice(b, today, today.plusDays(30), 10_000);

			mvc.perform(get("/api/invoices?q=boulangerie").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(1)))
					.andExpect(jsonPath("$[0].clientName").value("Boulangerie Martin"));
		}

		@Test
		void searches_by_invoice_number() throws Exception {
			long c = client("Client F");
			LocalDate today = LocalDate.now();
			invoice(c, today, today.plusDays(30), 10_000);

			mvc.perform(
							get("/api/invoices?q=FA-" + today.getYear()).header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(1)));
		}

		@Test
		void combines_criteria() throws Exception {
			long a = client("Alpha");
			long b = client("Beta");
			LocalDate today = LocalDate.now();
			long sentA = invoice(a, today, today.plusDays(30), 10_000);
			move(sentA, "SENT");
			invoice(b, today, today.plusDays(30), 10_000);

			mvc.perform(
							get("/api/invoices?status=SENT&clientId=" + a).header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(1)));

			mvc.perform(
							get("/api/invoices?status=SENT&clientId=" + b).header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$", hasSize(0)));
		}
	}

	@Nested
	@DisplayName("édition et duplication")
	class EditAndDuplicate {

		@Test
		void updates_a_draft_and_recomputes_its_totals() throws Exception {
			long c = client("Client G");
			LocalDate today = LocalDate.now();
			long id = invoice(c, today, today.plusDays(30), 10_000);

			mvc.perform(
							put("/api/invoices/" + id)
									.header(HttpHeaders.AUTHORIZATION, auth)
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											"""
											{"clientId": %d, "issueDate": "%s", "dueDate": "%s",
											 "lines": [{"description": "Ligne revue", "quantity": 3,
											            "unitPriceCents": 20000, "vatRateBp": 2000}]}
											""".formatted(c, today, today.plusDays(45))))
					.andExpect(status().isOk())
					// 3 × 200,00 = 600,00 HT => 720,00 TTC
					.andExpect(jsonPath("$.totalInclVatCents").value(72_000))
					.andExpect(jsonPath("$.lines", hasSize(1)))
					.andExpect(jsonPath("$.lines[0].description").value("Ligne revue"));
		}

		@Test
		void keeps_the_number_when_a_draft_is_edited() throws Exception {
			long c = client("Client H");
			LocalDate today = LocalDate.now();
			long id = invoice(c, today, today.plusDays(30), 10_000);

			MvcResult before =
					mvc.perform(get("/api/invoices/" + id).header(HttpHeaders.AUTHORIZATION, auth)).andReturn();
			String number = json.readTree(before.getResponse().getContentAsString()).get("number").asText();

			mvc.perform(
							put("/api/invoices/" + id)
									.header(HttpHeaders.AUTHORIZATION, auth)
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											"""
											{"clientId": %d, "issueDate": "%s", "dueDate": "%s",
											 "lines": [{"description": "X", "quantity": 1, "unitPriceCents": 100, "vatRateBp": 2000}]}
											""".formatted(c, today, today.plusDays(30))))
					// Renuméroter creuserait un trou dans une séquence qui doit être continue.
					.andExpect(jsonPath("$.number").value(number));
		}

		@Test
		void refuses_to_edit_a_sent_invoice() throws Exception {
			long c = client("Client I");
			LocalDate today = LocalDate.now();
			long id = invoice(c, today, today.plusDays(30), 10_000);
			move(id, "SENT");

			mvc.perform(
							put("/api/invoices/" + id)
									.header(HttpHeaders.AUTHORIZATION, auth)
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											"""
											{"clientId": %d, "issueDate": "%s", "dueDate": "%s",
											 "lines": [{"description": "X", "quantity": 1, "unitPriceCents": 100, "vatRateBp": 2000}]}
											""".formatted(c, today, today.plusDays(30))))
					.andExpect(status().isConflict());
		}

		@Test
		void duplicates_an_invoice_as_a_new_draft() throws Exception {
			long c = client("Client J");
			LocalDate today = LocalDate.now();
			long id = invoice(c, today.minusDays(10), today.plusDays(20), 45_000);
			move(id, "SENT");
			move(id, "PAID");

			mvc.perform(post("/api/invoices/" + id + "/duplicate").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.status").value("DRAFT"))
					.andExpect(jsonPath("$.number").value(not(is("FA-%d-0001".formatted(today.getYear())))))
					.andExpect(jsonPath("$.lines", hasSize(1)))
					.andExpect(jsonPath("$.totalInclVatCents").value(54_000))
					// L'émission repart d'aujourd'hui, l'écart d'échéance est conservé.
					.andExpect(jsonPath("$.issueDate").value(today.toString()))
					.andExpect(jsonPath("$.dueDate").value(today.plusDays(30).toString()));
		}

		@Test
		void the_original_is_untouched_by_a_duplication() throws Exception {
			long c = client("Client K");
			LocalDate today = LocalDate.now();
			long id = invoice(c, today, today.plusDays(30), 10_000);
			move(id, "SENT");

			mvc.perform(post("/api/invoices/" + id + "/duplicate").header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(status().isCreated());

			mvc.perform(get("/api/invoices/" + id).header(HttpHeaders.AUTHORIZATION, auth))
					.andExpect(jsonPath("$.status").value("SENT"))
					.andExpect(jsonPath("$.lines", hasSize(1)));
		}
	}
}
