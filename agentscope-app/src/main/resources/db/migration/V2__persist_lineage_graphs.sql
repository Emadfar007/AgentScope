CREATE TABLE run_graphs (run_id UUID PRIMARY KEY REFERENCES agent_runs(id), graph_json JSONB NOT NULL);
