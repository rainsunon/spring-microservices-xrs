-- Database and schema that hold analytics objects used by the report.

CREATE DATABASE IF NOT EXISTS ANALYTICS COMMENT = 'Parking analytics for financial reporting';
CREATE SCHEMA IF NOT EXISTS ANALYTICS.PUBLIC;

-- Grants: allow the reporting role to read from ANALYTICS
GRANT USAGE ON DATABASE ANALYTICS TO ROLE REPORTING_ROLE;
GRANT USAGE ON SCHEMA ANALYTICS.PUBLIC TO ROLE REPORTING_ROLE;
