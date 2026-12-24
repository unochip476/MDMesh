/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Read-only projection of the serial from telemetry TEXT, without exposing the full report. */
public class TelemetrySerialTypeHandler extends BaseTypeHandler<String> {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final int MAX_TELEMETRY_CHARS = 256 * 1024;

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String value, JdbcType jdbcType) throws SQLException {
        throw new SQLException("Telemetry serial projection is read-only");
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getString(columnIndex));
    }

    private static String parse(String telemetry) {
        if (telemetry == null || telemetry.length() > MAX_TELEMETRY_CHARS) return null;
        try {
            JsonNode root = JSON.readTree(telemetry);
            if (root == null) return null;
            JsonNode serial = root.path("identity").path("serial");
            if (!serial.isTextual()) return null;
            String value = serial.textValue().trim();
            return value.isEmpty() ? null : value;
        } catch (JsonProcessingException e) {
            // Legacy rows may contain invalid JSON. Do not log telemetry or identifiers.
            return null;
        }
    }
}
