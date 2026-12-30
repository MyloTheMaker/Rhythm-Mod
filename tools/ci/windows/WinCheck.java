package dev.rhythmmod.client.devices;

import com.sun.jna.*;
import com.sun.jna.win32.StdCallLibrary;
import dev.rhythmmod.wii.Remote;
import java.util.concurrent.TimeUnit;

/** Runs on a real Windows: do the calls work, and does a remote on the other end of a pipe get read? (There's no Bluetooth there.) */
public final class WinCheck {
    public interface Pipes extends StdCallLibrary { Pointer CreateNamedPipeW(WString name, int open, int mode, int max, int out, int in, int wait, Pointer sec); }
    static int bad;
    static void ok(boolean b, String s) { System.out.println((b ? "ok      " : "FAILED  ") + s); if (!b) bad++; }
    public static void main(String[] a) throws Exception {
        ok(WinWii.ours("\\\\?\\hid#{00001124-0000-1000-8000-00805f9b34fb}_vid&0002057e_pid&0306#8&1a2b&0&0000#{4d1e55b2-f16f-11cf-88cb-001111000030}") && WinWii.ours("\\\\?\\HID#VID_057E&PID_0306&MI_00#7&3#") && !WinWii.ours("\\\\?\\hid#vid_057e&pid_2009#7"), "which devices are remotes");
        ok(WinWii.paths().isEmpty(), "asked Windows for its devices");
        System.out.println("bluetooth here: " + WinWii.bluetooth());
        String[] said = {""};
        ok(WinWii.connect(4, () -> true, s -> said[0] = s) == 0, "connecting without Bluetooth says: " + said[0]);
        ok(WinWii.forget() == 0, "nothing to forget");
        // the sizes Windows wants: a wrong one gives another error than "no such device"
        try {
            NativeLibrary bt = NativeLibrary.getInstance(System.getenv("SystemRoot") + "\\System32\\bthprops.cpl");
            for (int size : new int[]{4, 5}) { Memory p = new Memory(8); p.setInt(0, size); Object r = bt.getFunction("BluetoothFindFirstRadio").invoke(Pointer.class, new Object[]{p, new com.sun.jna.ptr.PointerByReference()}); System.out.println("radio params size " + size + ": " + r + " error " + Native.getLastError()); }
            for (int[] size : new int[][]{{40, 560}, {36, 560}, {40, 556}}) { Memory p = new Memory(64), i = new Memory(600); p.clear(); i.clear(); p.setInt(0, size[0]); p.setInt(8, 1); i.setInt(0, size[1]); Object r = bt.getFunction("BluetoothFindFirstDevice").invoke(Pointer.class, new Object[]{p, i}); System.out.println("device sizes " + size[0] + "/" + size[1] + ": " + r + " error " + Native.getLastError()); }
            for (int size : new int[]{520, 516}) { Memory i = new Memory(600); i.clear(); i.setInt(0, size); System.out.println("radio info size " + size + ": " + bt.getFunction("BluetoothGetRadioInfo").invokeInt(new Object[]{Pointer.createConstant(4), i})); }
            for (String f : new String[]{"BluetoothAuthenticateDevice", "BluetoothEnumerateInstalledServices", "BluetoothSetServiceState", "BluetoothRemoveDevice", "BluetoothGetDeviceInfo", "BluetoothFindNextRadio", "BluetoothFindDeviceClose"}) bt.getFunction(f);
            ok(true, "Windows has every call we need");
        } catch (UnsatisfiedLinkError e) { System.out.println("no Bluetooth library on this Windows: " + e.getMessage()); }
        // a remote at the other end of a pipe: the same reading and writing as for the real one
        Pipes p = Native.load("kernel32", Pipes.class);
        Pointer h = p.CreateNamedPipeW(new WString("\\\\.\\pipe\\wii"), 3 | 0x40000000, 6, 1, 4096, 4096, 0, null);
        var fake = new dev.rhythmmod.song.DeviceTests.Fake();
        Remote.Link there = WinWii.wrap(h);
        Remote r = new Remote(WinWii.open("\\\\.\\pipe\\wii"), 0);
        Thread server = new Thread(() -> { try { while (true) { byte[] w = there.read(2); if (w != null && w.length > 0) fake.write(w); byte[] o = fake.out.poll(1, TimeUnit.MILLISECONDS); if (o != null) there.write(java.util.Arrays.copyOf(o, 22)); fake.send(); Thread.sleep(3); if (fake.out.size() > 50) fake.out.clear(); } } catch (Exception e) { System.out.println("server: " + e); } });
        server.setDaemon(true); server.start();
        Thread t = new Thread(r::run); t.start();
        Thread.sleep(1500);
        ok(r.alive && r.battery == 72, "a remote on a pipe answers: battery " + r.battery + " " + r.lost);
        fake.press(8); Thread.sleep(200); ok(r.down().contains(Remote.A), "and A gets through: " + r.down()); fake.press(0); Thread.sleep(200); ok(r.down().isEmpty(), "and lets go");
        fake.plugged(); Thread.sleep(700); ok(r.ext == Remote.Ext.NUNCHUK, "and a Nunchuk: " + r.ext);
        r.close(); t.join(3000); ok(!t.isAlive(), "and it closes");
        System.out.println(bad == 0 ? "ALL GOOD" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
