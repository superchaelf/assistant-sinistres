package fr.portfolio.sinistres.assistant;

import java.util.List;

import fr.portfolio.sinistres.recherche.RechercheDocumentaire;
import fr.portfolio.sinistres.recherche.Source;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AssistantController.class)
class AssistantControllerTest {

	private static final Source SOURCE = new Source(1, "Contrat vol", "Franchise", "300 euros.", 0.9);

	@Autowired
	MockMvc mvc;

	@MockitoBean
	RechercheDocumentaire recherche;

	@MockitoBean
	Redacteur redacteur;

	@Test
	void envoieLesSourcesPuisLeTextePuisLaFin() throws Exception {
		given(recherche.chercher("franchise ?")).willReturn(List.of(SOURCE));
		given(redacteur.rediger(anyString(), any())).willReturn(Flux.just("300 ", "euros [1]"));

		assertThat(poser("franchise ?")).containsSubsequence("event:sources", "Contrat vol", "event:texte", "300 ",
				"event:texte", "euros [1]", "event:fin");
	}

	@Test
	void nAppellePasLeRedacteurSansSource() throws Exception {
		given(recherche.chercher(anyString())).willReturn(List.of());

		assertThat(poser("recette ?")).contains(AssistantController.SANS_SOURCE);
		verifyNoInteractions(redacteur);
	}

	@Test
	void masqueLeDetailDesErreurs() throws Exception {
		given(recherche.chercher(anyString())).willReturn(List.of(SOURCE));
		given(redacteur.rediger(anyString(), any())).willReturn(Flux.error(new IllegalStateException("clé secrète")));

		assertThat(poser("franchise ?")).contains("event:erreur").doesNotContain("clé secrète");
	}

	@Test
	void refuseUneQuestionVide() throws Exception {
		mvc.perform(post("/api/questions").contentType(MediaType.APPLICATION_JSON).content("{\"texte\":\" \"}"))
			.andExpect(status().isBadRequest());
	}

	private String poser(String question) throws Exception {
		MvcResult debut = mvc
			.perform(post("/api/questions").contentType(MediaType.APPLICATION_JSON)
				.content("{\"texte\":\"" + question + "\"}"))
			.andReturn();
		return mvc.perform(asyncDispatch(debut))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(UTF_8);
	}

}
