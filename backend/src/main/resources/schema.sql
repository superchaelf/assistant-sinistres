CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS vector_store (
    id        uuid PRIMARY KEY,
    content   text NOT NULL,
    metadata  jsonb NOT NULL,
    embedding vector(384) NOT NULL
);

-- HNSW : index de recherche approchée, rapide même avec beaucoup de passages.
CREATE INDEX IF NOT EXISTS vector_store_embedding_idx
    ON vector_store USING hnsw (embedding vector_cosine_ops);

-- Actions proposées par l'assistant, en attente de la décision d'une personne.
CREATE TABLE IF NOT EXISTS proposition (
    id               uuid PRIMARY KEY,
    numero_sinistre  varchar(20) NOT NULL,
    titre            varchar(120) NOT NULL,
    echeance         date NOT NULL,
    motif            varchar(500) NOT NULL,
    question         varchar(1000) NOT NULL,
    statut           varchar(20) NOT NULL CHECK (statut IN ('EN_ATTENTE', 'EN_COURS', 'APPROUVEE', 'REFUSEE')),
    creee_le         timestamptz NOT NULL DEFAULT now(),
    decidee_le       timestamptz
);
