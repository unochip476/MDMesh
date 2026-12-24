/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource;

import com.hmdm.persistence.domain.Device;
import com.hmdm.rest.json.LookupItem;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** CSV of the last reported ICCIDs, not a live SIM-presence or slot-to-IMEI guarantee. */
final class SimInventoryCsv {
    private SimInventoryCsv() {
    }

    static String render(List<Device> devices) {
        StringBuilder csv = new StringBuilder("device_number,description,configuration,groups,serial,imeis,iccid,last_seen_utc\r\n");
        for (Device device : devices) {
            String[] iccids = device.getReportedIccids();
            if (iccids == null || iccids.length == 0) {
                append(csv, device, "");
            } else {
                for (String iccid : iccids) {
                    append(csv, device, iccid);
                }
            }
        }
        return csv.toString();
    }

    private static void append(StringBuilder csv, Device device, String iccid) {
        String groups = device.getGroups() == null ? "" : device.getGroups().stream()
                .map(LookupItem::getName).filter(Objects::nonNull).collect(Collectors.joining("; "));
        String lastSeen = device.getLastUpdate() == null ? "" : Instant.ofEpochMilli(device.getLastUpdate()).toString();
        String serial = device.getReportedSerial() != null ? device.getReportedSerial() : device.getSerial();
        String imeis = device.getReportedImeis() == null ? "" : Arrays.stream(device.getReportedImeis())
                .filter(Objects::nonNull).map(String::trim).filter(value -> !value.isEmpty())
                .distinct().collect(Collectors.joining("; "));
        String[] fields = {device.getNumber(), device.getDescription(), device.getConfigName(), groups,
                serial, imeis, iccid, lastSeen};
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) csv.append(',');
            csv.append(field(fields[i]));
        }
        csv.append("\r\n");
    }

    /** Quote each field and prevent formula evaluation, including after leading whitespace. */
    static String field(String value) {
        String text = value == null ? "" : value;
        if (text.matches("(?s)^[\\s\\p{Z}\\p{Cc}\\p{Cf}]*[=+@\\-＝＋＠－].*")
                || text.startsWith("\t") || text.startsWith("\r") || text.startsWith("\n")) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
