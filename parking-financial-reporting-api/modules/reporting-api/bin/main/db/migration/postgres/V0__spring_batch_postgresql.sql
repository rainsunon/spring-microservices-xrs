-- Spring Batch metadata schema for PostgreSQL
-- Source: https://github.com/spring-projects/spring-batch/blob/main/spring-batch-core/src/main/resources/org/springframework/batch/core/schema-postgresql.sql

CREATE TABLE IF NOT EXISTS BATCH_JOB_INSTANCE  (
                                                   JOB_INSTANCE_ID BIGINT PRIMARY KEY,
                                                   VERSION BIGINT,
                                                   JOB_NAME VARCHAR(100) NOT NULL,
    JOB_KEY VARCHAR(32) NOT NULL
    );
CREATE UNIQUE INDEX IF NOT EXISTS BATCH_JOB_INST_UN ON BATCH_JOB_INSTANCE(JOB_NAME, JOB_KEY);

CREATE TABLE IF NOT EXISTS BATCH_JOB_EXECUTION  (
                                                    JOB_EXECUTION_ID BIGINT PRIMARY KEY,
                                                    VERSION BIGINT,
                                                    JOB_INSTANCE_ID BIGINT NOT NULL,
                                                    CREATE_TIME TIMESTAMP NOT NULL,
                                                    START_TIME TIMESTAMP DEFAULT NULL,
                                                    END_TIME TIMESTAMP DEFAULT NULL,
                                                    STATUS VARCHAR(10),
    EXIT_CODE VARCHAR(2500) DEFAULT NULL,
    EXIT_MESSAGE VARCHAR(2500) DEFAULT NULL,
    LAST_UPDATED TIMESTAMP
    );
CREATE INDEX IF NOT EXISTS JOB_INST_EXEC_FK ON BATCH_JOB_EXECUTION(JOB_INSTANCE_ID);

CREATE TABLE IF NOT EXISTS BATCH_JOB_EXECUTION_PARAMS  (
                                                           JOB_EXECUTION_ID BIGINT NOT NULL,
                                                           TYPE_CD VARCHAR(6) NOT NULL,
    KEY_NAME VARCHAR(100) NOT NULL,
    STRING_VAL VARCHAR(250) DEFAULT NULL,
    DATE_VAL TIMESTAMP DEFAULT NULL,
    LONG_VAL BIGINT DEFAULT NULL,
    DOUBLE_VAL DOUBLE PRECISION DEFAULT NULL,
    IDENTIFYING CHAR(1) NOT NULL
    );

CREATE TABLE IF NOT EXISTS BATCH_STEP_EXECUTION  (
                                                     STEP_EXECUTION_ID BIGINT PRIMARY KEY,
                                                     VERSION BIGINT NOT NULL,
                                                     STEP_NAME VARCHAR(100) NOT NULL,
    JOB_EXECUTION_ID BIGINT NOT NULL,
    START_TIME TIMESTAMP NOT NULL,
    END_TIME TIMESTAMP DEFAULT NULL,
    STATUS VARCHAR(10),
    COMMIT_COUNT BIGINT,
    READ_COUNT BIGINT,
    FILTER_COUNT BIGINT,
    WRITE_COUNT BIGINT,
    READ_SKIP_COUNT BIGINT,
    WRITE_SKIP_COUNT BIGINT,
    PROCESS_SKIP_COUNT BIGINT,
    ROLLBACK_COUNT BIGINT,
    EXIT_CODE VARCHAR(2500) DEFAULT NULL,
    EXIT_MESSAGE VARCHAR(2500) DEFAULT NULL,
    LAST_UPDATED TIMESTAMP
    );
CREATE INDEX IF NOT EXISTS JOB_EXEC_STEP_FK ON BATCH_STEP_EXECUTION(JOB_EXECUTION_ID);

CREATE TABLE IF NOT EXISTS BATCH_STEP_EXECUTION_CONTEXT  (
                                                             STEP_EXECUTION_ID BIGINT PRIMARY KEY,
                                                             SHORT_CONTEXT VARCHAR(2500) NOT NULL,
    SERIALIZED_CONTEXT TEXT
    );
CREATE TABLE IF NOT EXISTS BATCH_JOB_EXECUTION_CONTEXT  (
                                                            JOB_EXECUTION_ID BIGINT PRIMARY KEY,
                                                            SHORT_CONTEXT VARCHAR(2500) NOT NULL,
    SERIALIZED_CONTEXT TEXT
    );

-- FKs
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'job_inst_exec_fk') THEN
ALTER TABLE BATCH_JOB_EXECUTION
    ADD CONSTRAINT job_inst_exec_fk FOREIGN KEY (JOB_INSTANCE_ID)
        REFERENCES BATCH_JOB_INSTANCE (JOB_INSTANCE_ID);
END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'job_exec_params_fk') THEN
ALTER TABLE BATCH_JOB_EXECUTION_PARAMS
    ADD CONSTRAINT job_exec_params_fk FOREIGN KEY (JOB_EXECUTION_ID)
        REFERENCES BATCH_JOB_EXECUTION (JOB_EXECUTION_ID);
END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'job_exec_step_fk') THEN
ALTER TABLE BATCH_STEP_EXECUTION
    ADD CONSTRAINT job_exec_step_fk FOREIGN KEY (JOB_EXECUTION_ID)
        REFERENCES BATCH_JOB_EXECUTION (JOB_EXECUTION_ID);
END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'step_exec_ctx_fk') THEN
ALTER TABLE BATCH_STEP_EXECUTION_CONTEXT
    ADD CONSTRAINT step_exec_ctx_fk FOREIGN KEY (STEP_EXECUTION_ID)
        REFERENCES BATCH_STEP_EXECUTION (STEP_EXECUTION_ID);
END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'job_exec_ctx_fk') THEN
ALTER TABLE BATCH_JOB_EXECUTION_CONTEXT
    ADD CONSTRAINT job_exec_ctx_fk FOREIGN KEY (JOB_EXECUTION_ID)
        REFERENCES BATCH_JOB_EXECUTION (JOB_EXECUTION_ID);
END IF;
END $$;
