package fr.portfolio.sinistres.recherche;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Recherche seule, sans rédaction : utilisée par l'agent Python. */
@RestController
class RechercheController {

	private final RechercheDocumentaire recherche;

	RechercheController(RechercheDocumentaire recherche) {
		this.recherche = recherche;
	}

	@PostMapping("/api/recherche")
	List<Source> chercher(@Valid @RequestBody Recherche demande) {
		return recherche.chercher(demande.texte());
	}

	record Recherche(@NotBlank @Size(max = 1000) String texte) {
	}

}
