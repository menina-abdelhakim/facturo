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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Tests de bout en bout de l'API sur un PostgreSQL réel fourni par Testcontainers.
 * Les tables sont vidées avant chaque test : l'ordre d'exécution ne doit jamais
 * changer le résultat.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiIntegrationTest {

	@Autowired MockMvc mvc;
	@Autowired ObjectMapper json;
	@Autowired JdbcTemplate jdbc;

	@BeforeEach
	void resetDatabase() {
		jdbc.execute(
				"TRUNCATE invoice_line, invoice, client, invoice_sequence RESTART IDENTITY CASCADE");
	}

	private long createClient(String name) throws Exception {
		MvcResult result =
				mvc.perform(
								post("/api/clients")
										.contentType(MediaType.APPLICATION_JSON)
										.content("""
												{"name": "%s", "email": "contact@exemple.fr"}
												""".formatted(name)))
						.andExpect(status().isCreated())
						.andReturn();

		return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
	}

	private String invoicePayload(long clientId, String lines) {
		LocalDate today = LocalDate.now();
		return """
				{"clientId": %d, "issueDate": "%s", "dueDate": "%s", "lines": [%s]}
				""".formatted(clientId, today, today.plusDays(30), lines);
	}

	@Nested
	@DisplayName("clients")
	class Clients {

		@Test
		void creates_reads_and_lists_a_client() throws Exception {
			long id = createClient("Boulangerie Martin");

			mvc.perform(get("/api/clients/" + id))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.name").value("Boulangerie Martin"));

			mvc.perform(get("/api/clients")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
		}

		@Test
		void refuses_a_client_without_a_name() throws Exception {
			mvc.perform(post("/api/clients").contentType(MediaType.APPLICATION_JSON).content("{}"))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.name").exists());
		}

		@Test
		void refuses_a_malformed_siret() throws Exception {
			mvc.perform(
							post("/api/clients")
									.contentType(MediaType.APPLICATION_JSON)
									.content("""
											{"name": "Test", "siret": "12345"}
											"""))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.siret").exists());
		}

		@Test
		void returns_404_for_an_unknown_client() throws Exception {
			mvc.perform(get("/api/clients/9999")).andExpect(status().isNotFound());
		}
	}

	@Nested
	@DisplayName("factures")
	class Invoices {

		@Test
		void creates_an_invoice_and_computes_its_totals() throws Exception {
			long clientId = createClient("Client A");

			mvc.perform(
							post("/api/invoices")
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											invoicePayload(
													clientId,
													"""
													{"description": "Développement", "quantity": 2, "unitPriceCents": 50000, "vatRateBp": 2000}
													""")))
					.andExpect(status().isCreated())
					// 2 × 500,00 € = 1 000,00 € HT, TVA 200,00 €, TTC 1 200,00 €
					.andExpect(jsonPath("$.totalExclVatCents").value(100_000))
					.andExpect(jsonPath("$.totalVatCents").value(20_000))
					.andExpect(jsonPath("$.totalInclVatCents").value(120_000))
					.andExpect(jsonPath("$.status").value("DRAFT"))
					.andExpect(jsonPath("$.late").value(false))
					.andExpect(jsonPath("$.number").value(matchesPattern("FA-\\d{4}-0001")));
		}

		@Test
		void numbers_invoices_sequentially() throws Exception {
			long clientId = createClient("Client B");
			String body =
					invoicePayload(
							clientId,
							"""
							{"description": "Prestation", "quantity": 1, "unitPriceCents": 10000, "vatRateBp": 2000}
							""");

			mvc.perform(post("/api/invoices").contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(jsonPath("$.number").value(matchesPattern("FA-\\d{4}-0001")));
			mvc.perform(post("/api/invoices").contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(jsonPath("$.number").value(matchesPattern("FA-\\d{4}-0002")));
		}

		@Test
		void groups_vat_by_rate_in_the_detail_view() throws Exception {
			long clientId = createClient("Client C");

			mvc.perform(
							post("/api/invoices")
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											invoicePayload(
													clientId,
													"""
													{"description": "Conseil", "quantity": 1, "unitPriceCents": 10000, "vatRateBp": 2000},
													{"description": "Repas", "quantity": 1, "unitPriceCents": 20000, "vatRateBp": 1000}
													""")))
					.andExpect(status().isCreated())
					.andExpect(jsonPath("$.vatByRate['2000']").value(2_000))
					.andExpect(jsonPath("$.vatByRate['1000']").value(2_000))
					.andExpect(jsonPath("$.lines", hasSize(2)));
		}

		@Test
		void refuses_an_invoice_without_lines() throws Exception {
			long clientId = createClient("Client D");

			mvc.perform(
							post("/api/invoices")
									.contentType(MediaType.APPLICATION_JSON)
									.content(invoicePayload(clientId, "")))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors.lines").exists());
		}

		@Test
		void refuses_a_due_date_before_the_issue_date() throws Exception {
			long clientId = createClient("Client E");
			LocalDate today = LocalDate.now();

			mvc.perform(
							post("/api/invoices")
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											"""
											{"clientId": %d, "issueDate": "%s", "dueDate": "%s",
											 "lines": [{"description": "X", "quantity": 1, "unitPriceCents": 100, "vatRateBp": 2000}]}
											""".formatted(clientId, today, today.minusDays(1))))
					.andExpect(status().isConflict());
		}

		@Test
		void refuses_an_invoice_for_an_unknown_client() throws Exception {
			mvc.perform(
							post("/api/invoices")
									.contentType(MediaType.APPLICATION_JSON)
									.content(
											invoicePayload(
													9999,
													"""
													{"description": "X", "quantity": 1, "unitPriceCents": 100, "vatRateBp": 2000}
													""")))
					.andExpect(status().isNotFound());
		}
	}

	@Nested
	@DisplayName("cycle de vie")
	class Lifecycle {

		private long createDraft() throws Exception {
			long clientId = createClient("Client F");
			MvcResult result =
					mvc.perform(
									post("/api/invoices")
											.contentType(MediaType.APPLICATION_JSON)
											.content(
													invoicePayload(
															clientId,
															"""
															{"description": "Prestation", "quantity": 1, "unitPriceCents": 10000, "vatRateBp": 2000}
															""")))
							.andReturn();
			return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
		}

		@Test
		void moves_from_draft_to_sent_to_paid() throws Exception {
			long id = createDraft();

			mvc.perform(
							patch("/api/invoices/" + id + "/status")
									.contentType(MediaType.APPLICATION_JSON)
									.content("{\"status\": \"SENT\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("SENT"));

			mvc.perform(
							patch("/api/invoices/" + id + "/status")
									.contentType(MediaType.APPLICATION_JSON)
									.content("{\"status\": \"PAID\"}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("PAID"));
		}

		@Test
		void refuses_to_reopen_a_paid_invoice() throws Exception {
			long id = createDraft();
			mvc.perform(
					patch("/api/invoices/" + id + "/status")
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"status\": \"SENT\"}"));
			mvc.perform(
					patch("/api/invoices/" + id + "/status")
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"status\": \"PAID\"}"));

			mvc.perform(
							patch("/api/invoices/" + id + "/status")
									.contentType(MediaType.APPLICATION_JSON)
									.content("{\"status\": \"SENT\"}"))
					.andExpect(status().isConflict());
		}

		@Test
		void refuses_to_delete_a_sent_invoice() throws Exception {
			long id = createDraft();
			mvc.perform(
					patch("/api/invoices/" + id + "/status")
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"status\": \"SENT\"}"));

			// Le numéro est consommé : le supprimer trouerait la numérotation.
			mvc.perform(delete("/api/invoices/" + id)).andExpect(status().isConflict());
		}

		@Test
		void allows_deleting_a_draft() throws Exception {
			long id = createDraft();
			mvc.perform(delete("/api/invoices/" + id)).andExpect(status().isNoContent());
			mvc.perform(get("/api/invoices/" + id)).andExpect(status().isNotFound());
		}

		@Test
		void refuses_to_delete_a_client_that_has_invoices() throws Exception {
			long clientId = createClient("Client G");
			mvc.perform(
					post("/api/invoices")
							.contentType(MediaType.APPLICATION_JSON)
							.content(
									invoicePayload(
											clientId,
											"""
											{"description": "X", "quantity": 1, "unitPriceCents": 100, "vatRateBp": 2000}
											""")));

			mvc.perform(delete("/api/clients/" + clientId)).andExpect(status().isConflict());
		}
	}
}
