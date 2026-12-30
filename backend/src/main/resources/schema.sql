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
