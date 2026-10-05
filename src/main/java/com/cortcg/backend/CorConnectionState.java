package com.cortcg.backend;

/** Connection to the CoR clan server, for the sidebar's status line. */
public enum CorConnectionState
{
	/** not connected (offline mode, or not logged in) */
	DISCONNECTED,
	/** connecting */
	CONNECTING,
	/** connected to the CoR clan server */
	CONNECTED,
	/** the last attempt failed */
	ERROR
}
