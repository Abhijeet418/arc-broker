-- init-schemas.sql
-- Runs once on first Postgres boot via docker-entrypoint-initdb.d
-- Creates isolated schemas for each microservice

CREATE SCHEMA IF NOT EXISTS auth;
CREATE SCHEMA IF NOT EXISTS wallet;
CREATE SCHEMA IF NOT EXISTS orders;
CREATE SCHEMA IF NOT EXISTS trades;
CREATE SCHEMA IF NOT EXISTS portfolio;
CREATE SCHEMA IF NOT EXISTS gtt;
CREATE SCHEMA IF NOT EXISTS notifications;
