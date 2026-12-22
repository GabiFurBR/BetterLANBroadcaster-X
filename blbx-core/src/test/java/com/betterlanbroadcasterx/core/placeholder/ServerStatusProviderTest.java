package com.betterlanbroadcasterx.core.placeholder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerStatusProviderTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "0.0.0.0", "::"})
    void listensOnEveryAddressWithoutServerIp(String serverIp) {
        assertTrue(ServerStatusProvider.listensOnEveryAddress(serverIp));
    }

    @ParameterizedTest
    @ValueSource(strings = {"192.168.0.10", "127.0.0.1", "play.example.com", "fd00::10"})
    void listensOnOneAddressWithServerIp(String serverIp) {
        assertFalse(ServerStatusProvider.listensOnEveryAddress(serverIp));
    }

    @Test
    void readsTheAddressOfAProxy() {
        assertTrue(ServerStatusProvider.listensOnEveryAddress(new InetSocketAddress(25577)));
        assertTrue(ServerStatusProvider.listensOnEveryAddress(new InetSocketAddress("0.0.0.0", 25577)));
        assertTrue(ServerStatusProvider.listensOnEveryAddress(new InetSocketAddress("::", 25577)));
        assertFalse(ServerStatusProvider.listensOnEveryAddress(new InetSocketAddress("192.168.0.10", 25577)));
        assertFalse(ServerStatusProvider.listensOnEveryAddress(
                InetSocketAddress.createUnresolved("play.example.com", 25577)));
        assertFalse(ServerStatusProvider.listensOnEveryAddress((InetSocketAddress) null));
    }
}
