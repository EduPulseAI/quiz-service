-- Sessions and topics point at the question bank instead of the local questions table.

-- A topic is a saved tag filter on the bank. Existing topics start with their name as the only tag.
ALTER TABLE topics ADD COLUMN tag_labels jsonb;
UPDATE topics SET tag_labels = jsonb_build_array(skill);
ALTER TABLE topics ALTER COLUMN tag_labels SET NOT NULL;
ALTER TABLE topics ADD COLUMN tag_mode varchar(8) NOT NULL DEFAULT 'ANY' CHECK (tag_mode IN ('ANY', 'ALL'));

-- current_question_id is now a bank question, asked at a version and with one exact option set.
-- Sessions from before keep the ID of their old question, with no version or option set.
ALTER TABLE sessions DROP CONSTRAINT fkpf833sgnhohd028gwcw20wsf6;
ALTER TABLE sessions ADD COLUMN topic_id uuid REFERENCES topics (id);
ALTER TABLE sessions ADD COLUMN current_question_version integer;
ALTER TABLE sessions ADD COLUMN current_option_set_id bigint REFERENCES mcq_option_set (id);
UPDATE sessions s SET topic_id = q.topic_id FROM questions q WHERE q.id = s.current_question_id;

-- Difficulty names were levels 1 to 5, as is the bank's intensity scale 1
ALTER TABLE sessions ADD COLUMN current_intensity integer;
UPDATE sessions SET current_intensity = CASE current_difficulty
    WHEN 'BEGINNER' THEN 1 WHEN 'EASY' THEN 2 WHEN 'INTERMEDIATE' THEN 3 WHEN 'HARD' THEN 4 WHEN 'ADVANCED' THEN 5 END;
ALTER TABLE sessions DROP COLUMN current_difficulty;

-- Their questions are not in the bank, so they cannot continue
UPDATE sessions SET status = 'COMPLETED', ended_at = COALESCE(ended_at, now()) WHERE status IS DISTINCT FROM 'COMPLETED';
