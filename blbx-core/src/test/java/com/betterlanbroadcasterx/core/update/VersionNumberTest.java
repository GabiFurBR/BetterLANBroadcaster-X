package com.betterlanbroadcasterx.core.update;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VersionNumberTest {

    @ParameterizedTest
    @CsvSource({
            "2.2.1, 2.2.0, true",
            "2.10.0, 2.9.9, true",
            "3.0.0, 2.99.99, true",
            "2.2.0, 2.2.0, false",
            "2.2, 2.2.0, false",
            "2.1.9, 2.2.0, false",
            "2.3.0, 2.2.0-SNAPSHOT, true",
            "latest, 2.2.0, false",
            "99999999999.0, 2.2.0, false"
    })
    void comparesVersions(String candidate, String current, boolean newer) {
        assertEquals(newer, VersionNumber.isNewer(candidate, current));
    }
}
