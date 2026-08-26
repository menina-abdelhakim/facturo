package dev.facturo.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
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

/**
 * Le PDF est vérifié en extrayant son texte, pas en comparant des octets : un
 * fichier PDF contient un horodatage et un identifiant aléatoires, donc deux
 * générations du même document ne sont jamais identiques bit à bit.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class InvoicePdfTest {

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

	@Test
	void renders_a_pdf_carrying_the_invoice_details() throws Exception {
		MvcResult clientResult =
				mvc.perform(
								post("/api/clients")
										.header(HttpHeaders.AUTHORIZATION, auth)
										.contentType(MediaType.APPLICATION_JSON)
										.content("""
												{"name": "Boulangerie Martin", "city": "Créteil", "siret": "12345678901234"}
												"""))
						.andExpect(status().isCreated())
						.andReturn();
		long clientId = json.readTree(clientResult.getResponse().getContentAsString()).get("id").asLong();

		LocalDate today = LocalDate.now();
		MvcResult invoiceResult =
				mvc.perform(
								post("/api/invoices")
										.header(HttpHeaders.AUTHORIZATION, auth)
										.contentType(MediaType.APPLICATION_JSON)
										.content(
												"""
												{"clientId": %d, "issueDate": "%s", "dueDate": "%s",
												 "lines": [{"description": "Développement applicatif", "quantity": 2,
												            "unitPriceCents": 50000, "vatRateBp": 2000}]}
												""".formatted(clientId, today, today.plusDays(30))))
						.andExpect(status().isCreated())
						.andReturn();
		long invoiceId = json.readTree(invoiceResult.getResponse().getContentAsString()).get("id").asLong();

		byte[] pdf =
				mvc.perform(get("/api/invoices/" + invoiceId + "/pdf").header(HttpHeaders.AUTHORIZATION, auth))
						.andExpect(status().isOk())
						.andExpect(content().contentType(MediaType.APPLICATION_PDF))
						.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
						.andReturn()
						.getResponse()
						.getContentAsByteArray();

		assertThat(pdf).isNotEmpty();
		// %PDF- : signature du format, vérifiée avant de tenter la lecture.
		assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");

		// PDFBox 2.x : PDDocument.load ; Loader n'apparaît qu'en 3.x.
		try (PDDocument document = PDDocument.load(pdf)) {
			String text = new PDFTextStripper().getText(document);

			assertThat(text).contains("Boulangerie Martin");
			assertThat(text).contains("FA-" + today.getYear());
			// Les accents doivent survivre à l'encodage du PDF.
			assertThat(text).contains("Développement applicatif");
			assertThat(text).contains("Créteil");
			assertThat(text).contains("12345678901234");
			// 2 × 500,00 € HT à 20 % => 1 200,00 € TTC
			assertThat(text).contains("1 000,00");
			assertThat(text).contains("200,00");
			assertThat(text).contains("1 200,00");
			// Un brouillon doit se signaler comme tel.
			assertThat(text).contains("BROUILLON");
			// Mention légale obligatoire sur une facture française.
			assertThat(text).contains("L441-10");
		}
	}

	@Test
	void refuses_to_render_an_unknown_invoice() throws Exception {
		mvc.perform(get("/api/invoices/999999/pdf").header(HttpHeaders.AUTHORIZATION, auth))
				.andExpect(status().isNotFound());
	}

	@Test
	void refuses_an_anonymous_download() throws Exception {
		mvc.perform(get("/api/invoices/1/pdf")).andExpect(status().isUnauthorized());
	}
}
