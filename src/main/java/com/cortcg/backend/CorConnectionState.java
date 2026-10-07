package com.cortcg.backend;

/** Connection to the CoR clan server, for the sidebar's status line. */
public enum CorConnectionState
{
	/** not connected (the server setting is off, not logged in, or not in a clan) */
	DISCONNECTED,
	/** connecting */
	CONNECTING,
	/** connected to the CoR clan server */
	CONNECTED,
	/** the last attempt failed */
	ERROR
}
