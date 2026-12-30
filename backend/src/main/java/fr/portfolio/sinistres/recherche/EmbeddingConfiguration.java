package fr.portfolio.sinistres.recherche;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import ai.onnxruntime.OrtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class EmbeddingConfiguration {

	private static final Logger log = LoggerFactory.getLogger(EmbeddingConfiguration.class);

	/** Modèle local : gratuit, et les documents ne sortent pas de la machine pour être indexés. */
	@Bean
	E5EmbeddingModel embeddingModel(@Value("${sinistres.embedding.base-url}") String baseUrl,
			@Value("${sinistres.embedding.cache}") Path cache) throws IOException, OrtException {
		return new E5EmbeddingModel(telecharger(baseUrl + "/tokenizer.json", cache.resolve("tokenizer.json")),
				telecharger(baseUrl + "/onnx/model_quantized.onnx", cache.resolve("model_quantized.onnx")));
	}

	/** Télécharge une seule fois. Le fichier temporaire évite de garder un modèle incomplet en cas de coupure. */
	private static Path telecharger(String url, Path cible) throws IOException {
		if (Files.exists(cible)) {
			return cible;
		}
		log.info("Premier démarrage : téléchargement de {}", url);
		Files.createDirectories(cible.getParent());
		Path temporaire = Files.createTempFile(cible.getParent(), "telechargement", ".tmp");
		try (InputStream flux = URI.create(url).toURL().openStream()) {
			Files.copy(flux, temporaire, StandardCopyOption.REPLACE_EXISTING);
			return Files.move(temporaire, cible, StandardCopyOption.REPLACE_EXISTING);
		}
		finally {
			Files.deleteIfExists(temporaire);
		}
	}

}
