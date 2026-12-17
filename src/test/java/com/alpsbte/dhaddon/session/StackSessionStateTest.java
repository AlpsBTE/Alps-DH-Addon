package com.alpsbte.dhaddon.session;

import com.alpsbte.dhaddon.Fixtures;
import com.alpsbte.dhaddon.net.ChannelMessage;
import com.alpsbte.dhaddon.net.ChannelProtocol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The session state machine of protocol section 5.1. No DH level is loaded here. */
class StackSessionStateTest {

	static final ChannelMessage.Hello HELLO = new ChannelMessage.Hello(1, 1, 0, "test", "test");
	static final ChannelMessage.StackInfo INFO = new ChannelMessage.StackInfo(List.of(Fixtures.ALPS));

	@BeforeEach
	void reset() {
		StackSession.reset();
	}

	@Test
	void handshake() {
		assertEquals(StackSession.Status.NO_CHANNEL, StackSession.snapshot().status());
		StackSession.onHelloSent(HELLO);
		assertEquals(StackSession.Status.HELLO_SENT, StackSession.snapshot().status());
		assertTrue(StackSession.helloSent());
		StackSession.onWelcome(new ChannelMessage.Welcome(1, 7));
		StackSession.onStackInfo(INFO, null);
		StackSession.Snapshot connected = StackSession.snapshot();
		assertEquals(StackSession.Status.CONNECTED, connected.status());
		assertEquals(INFO, connected.stackInfo());
		assertEquals(1, connected.helloCount());
	}

	@Test
	void stackInfoBeforeWelcomeIsIgnored() {
		StackSession.onHelloSent(HELLO);
		StackSession.onStackInfo(INFO, null);
		assertNull(StackSession.snapshot().stackInfo());
	}

	@Test
	void repeatedWelcomeKeepsTheStacksUntilTheNextStackInfo() {
		connect();
		StackSession.onHelloSent(HELLO);
		StackSession.onWelcome(new ChannelMessage.Welcome(1, 7));
		assertEquals(INFO, StackSession.snapshot().stackInfo());
		assertEquals(StackSession.Status.CONNECTED, StackSession.snapshot().status());
	}

	@Test
	void protocolOutsideOurRangeIsIncompatible() {
		// NO_PROTOCOL, and a version above the 1..1 we offered.
		for (int protocol : new int[] {ChannelProtocol.NO_PROTOCOL, ChannelProtocol.MAX_PROTOCOL_VERSION + 1}) {
			connect();
			StackSession.onWelcome(new ChannelMessage.Welcome(protocol, 0));
			assertEquals(StackSession.Status.INCOMPATIBLE, StackSession.snapshot().status(), "protocol " + protocol);
			assertNull(StackSession.snapshot().stackInfo());
			StackSession.onStackInfo(INFO, null);
			assertNull(StackSession.snapshot().stackInfo());
			StackSession.reset();
		}
	}

	@Test
	void resetClearsEverything() {
		connect();
		StackSession.reset();
		StackSession.Snapshot snapshot = StackSession.snapshot();
		assertEquals(new StackSession.Snapshot(StackSession.Status.NO_CHANNEL, null, null, 0, null, false, null), snapshot);
		assertFalse(StackSession.helloSent());
	}

	static void connect() {
		StackSession.onHelloSent(HELLO);
		StackSession.onWelcome(new ChannelMessage.Welcome(1, 7));
		StackSession.onStackInfo(INFO, null);
	}
}
