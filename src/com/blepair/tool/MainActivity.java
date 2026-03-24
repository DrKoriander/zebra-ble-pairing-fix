package com.blepair.tool;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Method;

public class MainActivity extends Activity {
    private static final String TAG = "BLEPair";
    private static final String ZQ220_MAC = "F4:60:77:45:F4:3D";
    private TextView statusText;
    
    private BroadcastReceiver bondReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1);
            int prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1);
            String msg = "Bond: " + prev + " -> " + state;
            Log.i(TAG, msg);
            if (statusText != null) statusText.setText(msg);
            
            if (state == BluetoothDevice.BOND_BONDED) {
                Toast.makeText(context, "BLE Pairing SUCCESS!", Toast.LENGTH_LONG).show();
            } else if (state == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING) {
                Toast.makeText(context, "Pairing FAILED", Toast.LENGTH_LONG).show();
            }
        }
    };
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        statusText = new TextView(this);
        statusText.setTextSize(20);
        statusText.setPadding(32, 32, 32, 32);
        setContentView(statusText);
        
        registerReceiver(bondReceiver, new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED));
        
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            BluetoothDevice device = adapter.getRemoteDevice(ZQ220_MAC);
            
            statusText.setText("Pairing with " + ZQ220_MAC + " via BLE...\nType=" + device.getType() + " Bond=" + device.getBondState());
            
            // Remove existing bond
            if (device.getBondState() != BluetoothDevice.BOND_NONE) {
                Method removeBond = device.getClass().getMethod("removeBond");
                removeBond.invoke(device);
                Thread.sleep(1000);
            }
            
            // createBond with TRANSPORT_LE = 2
            Method createBond = device.getClass().getMethod("createBond", int.class);
            boolean result = (Boolean) createBond.invoke(device, 2);
            
            String msg = "createBond(TRANSPORT_LE) = " + result;
            Log.i(TAG, msg);
            statusText.append("\n" + msg);
            
        } catch (Exception e) {
            Log.e(TAG, "Error", e);
            statusText.setText("ERROR: " + e.getMessage());
        }
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(bondReceiver); } catch (Exception e) {}
    }
}
