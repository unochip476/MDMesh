/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource;

import com.google.inject.Guice;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdm.persistence.DeviceDAO;
import com.hmdm.persistence.domain.Device;
import com.hmdm.persistence.domain.DeviceSearchRequest;
import com.hmdm.rest.json.LookupItem;
import com.hmdm.rest.json.PaginatedData;
import com.hmdm.rest.json.Response;
import com.hmdm.security.SecurityContext;
import com.hmdm.testsupport.Fakes;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class SimInventoryExportTest {
    private static final String ICCID_1 = "0012345678901234567";
    private static final String ICCID_2 = "0098765432101234567";
    private int reads;

    @Before
    public void setUp() {
        SecurityContext.init(Fakes.user(9, 4));
    }

    @After
    public void tearDown() {
        SecurityContext.release();
    }

    private DeviceResource resource() {
        Device allowed = new Device();
        allowed.setId(1);
        allowed.setNumber("visible");
        allowed.setReportedIccids(new String[]{ICCID_1, ICCID_2});
        allowed.setSerial("LEGACY");
        allowed.setReportedSerial("TEST-SERIAL");
        allowed.setReportedImeis(new String[]{"359881234567890", "359889876543210", "359881234567890"});
        allowed.setGroups(Collections.singletonList(new LookupItem(7, "Fleet")));
        DeviceDAO dao = new DeviceDAO(null, null, Guice.createInjector(), null, 3) {
            @Override
            public PaginatedData<Device> getAllDevices(DeviceSearchRequest request) {
                reads++;
                assertEquals("%search%", request.getValue());
                assertEquals(1000, request.getPageSize());
                assertFalse(request.getInventoryIdentityIds().isEmpty());
                return new PaginatedData<>(Collections.singletonList(allowed), 1);
            }
        };
        return new DeviceResource(dao, null, null, null, null, null, null);
    }

    private DeviceResource.SimInventoryExportRequest request(Integer... ids) {
        DeviceResource.SimInventoryExportRequest request = new DeviceResource.SimInventoryExportRequest();
        request.ids = Arrays.asList(ids);
        request.value = "search";
        return request;
    }

    @Test
    public void exportsBothReportedSimIdentifiers() {
        Response response = resource().exportSimInventory(request(1));
        assertEquals(Response.ResponseStatus.OK, response.getStatus());
        String csv = (String) response.getData();
        String prefix = "\"visible\",\"\",\"\",\"Fleet\",\"TEST-SERIAL\","
                + "\"359881234567890; 359889876543210\",";
        assertEquals("device_number,description,configuration,groups,serial,imeis,iccid,last_seen_utc", csv.split("\r\n")[0]);
        assertEquals(prefix + "\"" + ICCID_1 + "\",\"\"", csv.split("\r\n")[1]);
        assertEquals(prefix + "\"" + ICCID_2 + "\",\"\"", csv.split("\r\n")[2]);
        assertEquals(3, csv.split("\r\n").length);
    }

    @Test
    public void inaccessibleIdRefusesWholeExport() {
        Response response = resource().exportSimInventory(request(1, 2));
        assertEquals(Response.PERMISSION_DENIED().getMessage(), response.getMessage());
        assertNull(response.getData());
    }

    @Test
    public void rejectsDuplicateIdsWithoutQuerying() {
        assertEquals(Response.ResponseStatus.ERROR, resource().exportSimInventory(request(1, 1)).getStatus());
        assertEquals(0, reads);
    }

    @Test
    public void anonymousRequestDoesNotQuery() {
        SecurityContext.release();
        assertEquals(Response.PERMISSION_DENIED().getMessage(), resource().exportSimInventory(request(1)).getMessage());
        assertEquals(0, reads);
    }

    @Test
    public void missingSimReportIsNotAClaimOfRemoval() {
        Device device = new Device();
        device.setNumber("unknown");
        assertEquals("device_number,description,configuration,groups,serial,imeis,iccid,last_seen_utc\r\n"
                + "\"unknown\",\"\",\"\",\"\",\"\",\"\",\"\",\"\"\r\n",
                SimInventoryCsv.render(Collections.singletonList(device)));
    }

    @Test
    public void fallsBackToLegacySerialAndKeepsUnknownReportedImeisEmpty() {
        Device device = new Device();
        device.setNumber("legacy");
        device.setSerial("LEGACY-SERIAL");
        device.setImei("123456789012345");
        assertTrue(SimInventoryCsv.render(Collections.singletonList(device))
                .contains("\"legacy\",\"\",\"\",\"\",\"LEGACY-SERIAL\",\"\",\"\",\"\"\r\n"));
    }

    @Test
    public void internalExportProjectionIsNotAvailableToPublicJson() throws Exception {
        ObjectMapper json = new ObjectMapper();
        DeviceSearchRequest search = json.readValue("{\"inventoryIdentityIds\":[1]}", DeviceSearchRequest.class);
        assertNull(search.getInventoryIdentityIds());
        search.setInventoryIdentityIds(Collections.singletonList(1));
        assertFalse(json.writeValueAsString(search).contains("inventoryIdentityIds"));
        Device device = new Device();
        device.setReportedSerial("internal");
        assertFalse(json.readTree(json.writeValueAsString(device)).has("reportedSerial"));
        assertNull(json.readValue("{\"reportedSerial\":\"internal\"}", Device.class).getReportedSerial());
    }

    @Test
    public void quotesFieldsAndNeutralizesSpreadsheetFormulas() {
        assertEquals("\"a,\"\"b\"\"\nline\"", SimInventoryCsv.field("a,\"b\"\nline"));
        assertEquals("\"'  =SUM(1,2)\"", SimInventoryCsv.field("  =SUM(1,2)"));
        assertEquals("\"'\t@x\"", SimInventoryCsv.field("\t@x"));
        assertEquals("\"" + ICCID_1 + "\"", SimInventoryCsv.field(ICCID_1));
    }
}
