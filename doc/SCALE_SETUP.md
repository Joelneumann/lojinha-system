# Toledo Prix 3 Plus Scale Setup Guide

This guide explains how to configure a **Toledo Prix 3 Plus** scale and connect it to **Lojinha Desktop** (Windows & macOS).

---

## 1. Configure the Prix 3 Plus Scale

1. Power on the scale with the platter empty (`0.000`).
2. Press **`MODO`**.
3. Enter the technical password **`2011`** and press **`MODO`** again.
4. Press **`ENTRAR`** repeatedly to step through the configuration parameters until you reach **`C13`**:
   - **`C13`** (Interface): Set to **`USB`** if connecting directly via USB cable *(or **`SERIAL`** if using an RS-232-to-USB adapter)*. Press the **On/Off** button to change the value.
   - **`C14`** (Protocol): Press **`ENTRAR`** to advance to `C14` and set it to **`Prt3`**.
   - **`C15`** (Baud Rate): Press **`ENTRAR`** to advance to `C15` and set it to **`9600`** (default serial format: 8 data bits, no parity, 1 stop bit — `8N1`).
5. Press **`CÓDIGO`** (or press `ENTRAR` through the remaining parameters) to save and return to normal weighing mode.

---

## 2. Connect the Scale to Your Computer

Plug the scale into your Windows kiosk PC or Mac:
- **Windows**: Appears as a COM port (e.g., `COM3`, `COM4`).
- **macOS**: Appears as a `cu.*` device (e.g., `cu.usbmodem2070335253471` or `cu.usbserial-*`).

> **Note:** Scale connection settings are stored **locally per machine** (outside the Room database), so database backups can be restored between Windows and macOS without overwriting each machine's port configuration.

---

## 3. Enable and Test in Lojinha Desktop

1. Open **Lojinha Desktop** → **Admin → Settings**.
2. Find the **Scale (Prix 3 Plus Serial)** card and turn **Enable Serial Scale** **ON**.
3. Click **Refresh** if your port is not listed yet, then select your port from the **Serial Port** dropdown.
4. Keep **Baud Rate** at **`9600`** (matching `C15`).
5. Check the **Live Test Readout** bar:
   - Place an item on the scale and confirm it updates from `Settling…` to `<weight> kg · Stable`.
   - You can unplug and replug the USB cable at any time; Lojinha automatically reconnects (matching the port name, USB serial number, or USB Vendor/Product ID).

---

## 4. Using the Scale in Lojinha

### POS Weight Modal (`WeightInputDialog`)
- **Adding a new weighted item**: The weight field automatically fills once the scale reading is stable (`> 0`). The scale bar shows an **emerald border** when auto-input is active.
- **Manual editing / Editing an existing cart item**: Typing manually or opening an existing item pauses auto-fill so your value is not overwritten. Click **Use Scale** on the right side of the bar to apply the current scale reading and re-enable auto-fill.

### Admin Veggie Matrix (`AdminVeggieSettlementMatrix`)
- Click any **weight-based cell** (`kg`, `g`, or decimal-enabled unit).
- Place the item on the scale and either press **`F10`** or click **Use Scale (F10)** in the compact bar above the matrix.
- Lojinha writes the weight (formatted for that row's unit) into the focused cell and automatically advances focus to the next cell (same as pressing `Tab`).
- Non-weight cells (e.g., pieces/units) keep the scale button disabled to prevent accidental overwrites.

---

## 5. Troubleshooting

| Symptom | What to Check |
|---|---|
| **No serial ports detected** | Ensure the USB cable is plugged in, click **Refresh**, and check Windows Device Manager (Ports) or macOS `/dev/cu.*`. On Windows, install the Toledo/CDC USB driver if the port shows an unknown device warning. |
| **Shows `Scale disconnected` even when plugged in** | Verify the scale is powered on, **`C13 = USB`** (or `SERIAL`), **`C14 = Prt3`**, and **`C15 = 9600`**. |
| **Stuck on `Connecting…` / no weight updates** | Confirm no other software (e.g., a terminal monitor or Python test script) currently has the serial port open. |
