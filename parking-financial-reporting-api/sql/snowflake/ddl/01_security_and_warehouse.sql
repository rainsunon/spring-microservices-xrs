-- Create a minimal read-only role and a small warehouse for the worker.

-- Role
CREATE ROLE IF NOT EXISTS REPORTING_ROLE;

-- Warehouse (size XS; auto-suspend to control cost)
CREATE WAREHOUSE IF NOT EXISTS WH_REPORTING_XS
  WAREHOUSE_SIZE = 'XSMALL'
  AUTO_SUSPEND = 60       -- seconds
  AUTO_RESUME = TRUE
  INITIALLY_SUSPENDED = TRUE;

-- Create a technical user (or manage via your IdP; password here only for dev)
-- CREATE USER IF NOT EXISTS REPORT_ROBOT PASSWORD = '<set-me>' DEFAULT_ROLE = REPORTING_ROLE DEFAULT_WAREHOUSE = WH_REPORTING_XS;
-- GRANT ROLE REPORTING_ROLE TO USER REPORT_ROBOT;
