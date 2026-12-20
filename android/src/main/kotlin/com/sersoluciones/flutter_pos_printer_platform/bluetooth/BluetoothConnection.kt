/*
 * Copyright (C) 2014 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.sersoluciones.flutter_pos_printer_platform.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.Bundle
import android.os.Handler
import android.util.Log
import com.sersoluciones.flutter_pos_printer_platform.R
import io.flutter.plugin.common.MethodChannel
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * This class does all the work for setting up and managing Bluetooth
 * connections with other devices. It has a thread that listens for
 * incoming connections, a thread for connecting with a device, and a
 * thread for performing data transmissions when connected.
 */
class BluetoothConnection constructor(handler: Handler) : IBluetoothConnection {


    // Member fields
    private val mAdapter: BluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    private val mHandler: Handler
    private var mConnectThread: ConnectThread? = null
    private var mConnectedThread: ConnectedThread? = null
    private var mState: Int

    /**
     * Constructor. Prepares a new BluetoothChat session.
     */
    init {
        mState = BluetoothConstants.STATE_NONE
        mHandler = handler
    }

    /**
     * Return the current connection state.
     * Set the current state of the chat connection
     *
     * state An integer defining the current connection state
     */
    @get:Synchronized
    @set:Synchronized
    override var state: Int
        get() = mState
        set(state) {
//          Log.d(TAG, "setState() " + mState + " -> " + state);
            if (state != BluetoothConstants.STATE_FAILED && state != BluetoothConstants.STATE_CONNECTED)
            // Give the new state to the Handler so the UI Activity can update
                mHandler.obtainMessage(BluetoothConstants.MESSAGE_STATE_CHANGE, state, -1).sendToTarget()
            if (state == BluetoothConstants.STATE_FAILED) mState = BluetoothConstants.STATE_NONE
            mState = state
        }

    /**
     * Start the ConnectThread to initiate a connection to a remote device.
     *
     * @param address The BluetoothDevice address to connect
     */
    @Synchronized
    override fun connect(address: String, result: MethodChannel.Result) {
        if (!address.matches(Regex(BluetoothConstants.BLUETOOTH_REGEX))) return
        Log.d(TAG, "connect to: $address")
        val device = mAdapter.getRemoteDevice(address)

        // Cancel any thread attempting to make a connection
        if (mState == BluetoothConstants.STATE_CONNECTING) {
            if (mConnectThread != null) {
                mConnectThread!!.cancel()
                mConnectThread = null
            }
        }

        // Cancel any thread currently running a connection
        if (mConnectedThread != null) {
            mConnectedThread!!.cancel()
            mConnectedThread = null
        }

        // Start the thread to connect with the given device
        mConnectThread = ConnectThread(device, result)
        mConnectThread!!.start()
        state = BluetoothConstants.STATE_CONNECTING

    }

    /**
     * Start the ConnectedThread to begin managing a Bluetooth connection
     *
     * @param socket The BluetoothSocket on which the connection was made
     * @param device The BluetoothDevice that has been connected
     */
    @Synchronized
    private fun connected(socket: BluetoothSocket, device: BluetoothDevice, result: MethodChannel.Result) {
//        Log.d(TAG, "connected");

        // Cancel the thread that completed the connection
        if (mConnectThread != null) {
            mConnectThread!!.cancel()
            mConnectThread = null
        }

        // Cancel any thread currently running a connection
        if (mConnectedThread != null) {
            mConnectedThread!!.cancel()
            mConnectedThread = null
        }

        // Start the thread to manage the connection and perform transmissions
        mConnectedThread = ConnectedThread(socket)
        mConnectedThread!!.start()

        // Send the name of the connected device back to the UI Activity
        val msg = mHandler.obtainMessage(BluetoothConstants.MESSAGE_DEVICE_NAME)
        val bundle = Bundle()
        bundle.putString(BluetoothConstants.DEVICE_NAME, device.name)
        msg.data = bundle
        mHandler.sendMessage(msg)
        state = BluetoothConstants.STATE_CONNECTED

        // Give the new state to the Handler so the UI Activity can update
        mHandler.obtainMessage(BluetoothConstants.MESSAGE_STATE_CHANGE, state, -1, result).sendToTarget()
    }

    /**
     * Stop all threads
     */
    @Synchronized
    override fun stop() {
//        Log.d(TAG, "stop");
        if (mConnectThread != null) {
            mConnectThread!!.cancel()
            mConnectThread = null
        }
        if (mConnectedThread != null) {
            mConnectedThread!!.cancel()
            mConnectedThread = null
        }
        state = BluetoothConstants.STATE_NONE
    }

    /**
     * Write to the ConnectedThread in an unsynchronized manner
     *
     * @param out The bytes to write
     * @see ConnectedThread.write
     */
    override fun write(out: ByteArray?): Boolean {
        // Create temporary object
        var r: ConnectedThread?
        // Synchronize a copy of the ConnectedThread
        synchronized(this) {
            if (mState != BluetoothConstants.STATE_CONNECTED) return false
            r = mConnectedThread
        }
        // Perform the write unsynchronized
        return r?.write(out) ?: false
    }

    /**
     * A write hit a closed socket: the printer went to sleep, out of range or
     * reset while we still believed we were connected. Drop the threads and go
     * back to STATE_NONE so the next connect() opens a fresh socket, instead of
     * every later print "succeeding" into a dead one.
     */
    private fun writeFailed() {
        Log.w(TAG, "write failed - the Bluetooth link is gone")
        stop()
    }

    /**
     * Indicate that the connection attempt failed and notify the UI Activity.
     */
    private fun connectionFailed(result: MethodChannel.Result) {
        // Send a failure message back to the Activity
//        Log.e(TAG, "Connection Error");
        val msg = mHandler.obtainMessage(BluetoothConstants.MESSAGE_TOAST)
        val bundle = Bundle()
        bundle.putInt(TOAST, R.string.fail_connect_bt)
        msg.data = bundle
        mHandler.sendMessage(msg)
        state = BluetoothConstants.STATE_FAILED

        // Give the new state to the Handler so the UI Activity can update
        mHandler.obtainMessage(BluetoothConstants.MESSAGE_STATE_CHANGE, state, -1, result).sendToTarget()

        state = BluetoothConstants.STATE_NONE
    }

    /**
     * Indicate that the connection was lost and notify the UI Activity.
     * Ignored when [thread] is no longer the active connection, because it was
     * closed on purpose by stop() or replaced by a new connect().
     */
    @Synchronized
    private fun connectionLost(thread: ConnectedThread) {
        if (mConnectedThread !== thread) return
        thread.cancel()
        mConnectedThread = null
        // Send a failure message back to the Activity
        val msg = mHandler.obtainMessage(BluetoothConstants.MESSAGE_TOAST)
        val bundle = Bundle()
        bundle.putInt(TOAST, R.string.lost_connection_bt)
        msg.data = bundle
        mHandler.sendMessage(msg)
        state = BluetoothConstants.STATE_NONE
    }

    /**
     * This thread runs while attempting to make an outgoing connection
     * with a device. It runs straight through; the connection either
     * succeeds or fails.
     */
    private inner class ConnectThread(
        private val mmDevice: BluetoothDevice,
        private val mmResult: MethodChannel.Result,
    ) : Thread() {
        private val mmSocket: BluetoothSocket?
        override fun run() {
//            Log.i(TAG, "BEGIN mConnectThread");
            name = "ConnectThread"
            if (mmSocket == null) {

                // Reset the ConnectThread because we're done
                synchronized(this@BluetoothConnection) { mConnectThread = null }
                connectionFailed(mmResult)
                return
            }

            // Make a connection to the BluetoothSocket
            try {
                // Always cancel discovery because it will slow down a connection
                mAdapter.cancelDiscovery()
                // This is a blocking call and will only return on a
                // successful connection or an exception
                mmSocket.connect()
            } catch (e: IOException) {

                // Close the socket
                try {
                    mmSocket.close()
                } catch (e2: IOException) {
                    Log.e(TAG, "unable to close() socket during connection failure")
                }

                // Reset the ConnectThread because we're done
                synchronized(this@BluetoothConnection) { mConnectThread = null }
                connectionFailed(mmResult)
                return
            } catch (e: NullPointerException) {
                try {
                    mmSocket.close()
                } catch (e2: IOException) {
                }
                synchronized(this@BluetoothConnection) { mConnectThread = null }
                connectionFailed(mmResult)
                return
            } catch (e: SecurityException) {
                // The system refused the connection for lack of a Bluetooth
                // permission: BLUETOOTH_CONNECT / BLUETOOTH_SCAN not granted on
                // Android 12+, or an OEM stack (e.g. Xiaomi) that still enforces
                // the legacy BLUETOOTH permission at connect time. Left uncaught
                // it kills the whole process from this background thread, and
                // the auto-reconnect loop re-arms it every few seconds. Report a
                // failed connection like any other refused socket instead.
                Log.e(TAG, "connect() refused by the system: ${e.message}")
                try {
                    mmSocket.close()
                } catch (e2: IOException) {
                    Log.e(TAG, "unable to close() socket during connection failure")
                }
                synchronized(this@BluetoothConnection) { mConnectThread = null }
                connectionFailed(mmResult)
                return
            }

            // Reset the ConnectThread because we're done
            synchronized(this@BluetoothConnection) { mConnectThread = null }

            // Start the connected thread
            connected(mmSocket, mmDevice, mmResult)
        }

        fun cancel() {
            try {
                mmSocket?.close()
            } catch (e: IOException) {
                Log.e(TAG, "close() of connect socket failed")
            }
        }

        init {
            var tmp: BluetoothSocket? = null

            // Get a BluetoothSocket for a connection with the
            // given BluetoothDevice
            try {
                tmp = mmDevice.createInsecureRfcommSocketToServiceRecord(SampleGattAttributes.SPP_UUID)
            } catch (e: IOException) {
                Log.e(TAG, "Socket: create() failed")
            }
            mmSocket = tmp

        }
    }

    /**
     * This thread runs during a connection with a remote device.
     * It handles all incoming and outgoing transmissions.
     */
    private inner class ConnectedThread(private val mmSocket: BluetoothSocket) : Thread() {

        private val mmInStream: InputStream? = mmSocket.inputStream
        private val mmOutStream: OutputStream? = mmSocket.outputStream
        private val mmBuffer: ByteArray = ByteArray(1024) // mmBuffer store for the stream

        override fun run() {
            var numBytes: Int // bytes returned from read()

            // Keep listening to the InputStream while connected
            while (true) {

                // Read from the InputStream.
                numBytes = try {
                    mmInStream?.read(mmBuffer) ?: 0
                } catch (e: IOException) {
//                    Log.d(TAG, "Input stream was disconnected", e)
                    connectionLost(this)
                    break
                }
                // Send the obtained bytes to the UI Activity
                val readMsg = mHandler.obtainMessage(BluetoothConstants.MESSAGE_READ, numBytes, -1, mmBuffer)
                readMsg.sendToTarget()

            }
        }

        /**
         * Writes [bytes] to the socket. Returns false — and marks the link lost —
         * when the stream throws: the old code swallowed the IOException behind
         * an English toast and the caller was told the print succeeded.
         */
        fun write(bytes: ByteArray?): Boolean {
            try {
                mmOutStream?.write(bytes)
                mmOutStream?.flush()
            } catch (e: IOException) {
                Log.e(TAG, "Exception during write: ${e.message}")
                writeFailed()
                return false
            }

            // Share the sent message back to the UI Activity
            val writtenMsg = mHandler.obtainMessage(BluetoothConstants.MESSAGE_WRITE, -1, -1, mmBuffer)
            writtenMsg.sendToTarget()
            return true
        }

        fun cancel() {
//            try {
//                mmInStream.close()
//            } catch (ignored: Exception) {
//            }
//            try {
//                mmOutStream.close()
//            } catch (ignored: Exception) {
//            }
            try {
                mmSocket.close()
            } catch (e: IOException) {
                Log.e(TAG, "close() of connect socket failed")
            }
        }


    }

    companion object {


        // Key names received from the BluetoothChatService Handler
        const val TOAST = "toast"

        //Intent data
        //    public static final String SERVICE_BT_CHANGE_STATE = "com.ospinn.gettze.BT_CHG_STATE";
        // Debugging
        private const val TAG = "BluetoothConnection"


    }


}