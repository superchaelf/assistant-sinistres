package fr.portfolio.sinistres.recherche;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Transforme un texte en vecteur de 384 nombres avec multilingual-e5-small, exécuté localement.
 * Deux textes de sens proche donnent deux vecteurs proches, même sans mots communs.
 *
 * <p>Les modèles E5 attendent un préfixe : « query: » pour une question, « passage: » pour un document.
 */
class E5EmbeddingModel extends AbstractEmbeddingModel implements AutoCloseable {

	static final int DIMENSIONS = 384;

	private final OrtEnvironment environnement = OrtEnvironment.getEnvironment();

	private final HuggingFaceTokenizer tokenizer;

	private final OrtSession session;

	E5EmbeddingModel(Path fichierTokenizer, Path fichierModele) throws IOException, OrtException {
		this.tokenizer = HuggingFaceTokenizer.newInstance(fichierTokenizer,
				Map.of("truncation", "true", "maxLength", "512"));
		this.session = environnement.createSession(fichierModele.toString(), new OrtSession.SessionOptions());
	}

	@Override
	public float[] embed(String question) {
		return vectoriser("query: " + question);
	}

	@Override
	public float[] embed(Document document) {
		return vectoriser(getEmbeddingContent(document));
	}

	/** Utilisé par PgVectorStore lors de l'ajout de documents. */
	@Override
	public String getEmbeddingContent(Document document) {
		return "passage: " + document.getText();
	}

	@Override
	public EmbeddingResponse call(EmbeddingRequest requete) {
		List<Embedding> resultats = new ArrayList<>();
		for (String texte : requete.getInstructions()) {
			resultats.add(new Embedding(vectoriser(texte), resultats.size()));
		}
		return new EmbeddingResponse(resultats);
	}

	@Override
	public int dimensions() {
		return DIMENSIONS;
	}

	private float[] vectoriser(String texte) {
		// 1. Le tokenizer découpe le texte en morceaux de mots, identifiés par des nombres.
		Encoding encodage = tokenizer.encode(texte);
		Map<String, OnnxTensor> entrees = new HashMap<>();
		try {
			entrees.put("input_ids", tenseur(encodage.getIds()));
			entrees.put("attention_mask", tenseur(encodage.getAttentionMask()));
			if (session.getInputNames().contains("token_type_ids")) {
				entrees.put("token_type_ids", tenseur(encodage.getTypeIds()));
			}
			// 2. Le modèle produit un vecteur par token.
			try (OrtSession.Result resultat = session.run(entrees)) {
				float[][][] parToken = (float[][][]) resultat.get("last_hidden_state").orElseThrow().getValue();
				// 3. On fait la moyenne pour obtenir un seul vecteur pour tout le texte.
				return moyenneNormalisee(parToken[0]);
			}
		}
		catch (OrtException e) {
			throw new IllegalStateException("Échec du calcul de l'embedding", e);
		}
		finally {
			entrees.values().forEach(OnnxTensor::close);
		}
	}

	private OnnxTensor tenseur(long[] valeurs) throws OrtException {
		return OnnxTensor.createTensor(environnement, new long[][] { valeurs });
	}

	static float[] moyenneNormalisee(float[][] vecteurs) {
		float[] somme = new float[vecteurs[0].length];
		for (float[] vecteur : vecteurs) {
			for (int i = 0; i < somme.length; i++) {
				somme[i] += vecteur[i];
			}
		}
		double norme = 0;
		for (float v : somme) {
			norme += v * v;
		}
		norme = Math.sqrt(norme);
		for (int i = 0; i < somme.length; i++) {
			somme[i] /= (float) norme;
		}
		return somme;
	}

	@Override
	public void close() throws OrtException {
		session.close();
		tokenizer.close();
	}

}
