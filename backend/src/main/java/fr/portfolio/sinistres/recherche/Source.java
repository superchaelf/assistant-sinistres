package fr.portfolio.sinistres.recherche;

/** Passage retrouvé, numéroté pour être cité [1], [2]... dans la réponse. */
public record Source(int numero, String titre, String section, String extrait, double score) {
}
