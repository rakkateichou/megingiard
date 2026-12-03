package com.stormpanda.megingiard.mirrorserver;

import android.os.IBinder;
import android.os.SystemClock;
import android.view.InputDevice;

import java.lang.reflect.Method;

/**
 * Makes an Android physical keyboard layout the current one of an input device. megingiard_privd runs it through
 * {@code app_process} under the shell UID, which holds {@code SET_KEYBOARD_LAYOUT}, so that the key positions the
 * Megingiard Virtual Keyboard sends type the characters its on-screen layout shows (ЙЦУКЕН needs Android's Russian
 * layout):
 *
 * <pre>
 * CLASSPATH=megingiard_mirror.dex app_process / com.stormpanda.megingiard.mirrorserver.KeyboardLayoutSwitcher \
 *     "Megingiard Virtual Keyboard" keyboard_layout_russian
 * </pre>
 *
 * <p>The layout is named by the last part of its descriptor (Android's own ones are
 * {@code com.android.inputdevices/com.android.inputdevices.InputDeviceReceiver/keyboard_layout_*}). It is added to the
 * device's layouts if needed and made the current one; Android keeps that per device across reboots. Uses the
 * Android 13 {@code IInputManager} calls (Android 14 keys layouts by input method instead and fails here).
 */
public final class KeyboardLayoutSwitcher {
    static final int EXIT_OK = 0;
    static final int EXIT_USAGE = 1;
    static final int EXIT_NO_DEVICE = 2;
    static final int EXIT_NO_LAYOUT = 3;
    static final int EXIT_FAILED = 4;

    private static final String INPUT_SERVICE = "input";
    private static final String I_INPUT_MANAGER = "android.hardware.input.IInputManager";
    /** privd asks right after creating the keyboard, before Android may have added it. */
    private static final long DEVICE_WAIT_MS = 3_000L;
    private static final long DEVICE_POLL_MS = 100L;
    private static final int ARGS_COUNT = 2;

    private KeyboardLayoutSwitcher() {}

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length != ARGS_COUNT || args[0].isEmpty() || !isLayoutName(args[1])) {
            System.err.println("usage: KeyboardLayoutSwitcher <input device name> <keyboard_layout_name>");
            return EXIT_USAGE;
        }
        String deviceName = args[0];
        try {
            Class<?> iim = Class.forName(I_INPUT_MANAGER);
            Object im = inputManager(iim);
            Object identifier = waitForDevice(iim, im, deviceName);
            if (identifier == null) {
                System.err.println("KeyboardLayoutSwitcher: no input device named " + deviceName);
                return EXIT_NO_DEVICE;
            }
            String layout = findLayout(layoutDescriptors(iim, im), args[1]);
            if (layout == null) {
                System.err.println("KeyboardLayoutSwitcher: no keyboard layout " + args[1]);
                return EXIT_NO_LAYOUT;
            }
            Class<?> idClass = identifier.getClass();
            Object current = iim.getMethod("getCurrentKeyboardLayoutForInputDevice", idClass).invoke(im, identifier);
            if (layout.equals(current)) {
                System.out.println("KeyboardLayoutSwitcher: " + deviceName + " already uses " + layout);
                return EXIT_OK;
            }
            iim.getMethod("addKeyboardLayoutForInputDevice", idClass, String.class).invoke(im, identifier, layout);
            iim.getMethod("setCurrentKeyboardLayoutForInputDevice", idClass, String.class).invoke(im, identifier, layout);
            System.out.println("KeyboardLayoutSwitcher: " + deviceName + " now uses " + layout);
            return EXIT_OK;
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.err.println("KeyboardLayoutSwitcher: failed: " + e);
            return EXIT_FAILED;
        }
    }

    /** Layout names are the last part of a descriptor: letters, digits and underscores only. */
    static boolean isLayoutName(String name) {
        return name.matches("[A-Za-z0-9_]+");
    }

    /** The descriptor among [descriptors] whose last part is [name], or null. */
    static String findLayout(String[] descriptors, String name) {
        String suffix = "/" + name;
        for (String descriptor : descriptors) {
            if (descriptor != null && descriptor.endsWith(suffix)) return descriptor;
        }
        return null;
    }

    private static Object inputManager(Class<?> iim) throws ReflectiveOperationException {
        IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, INPUT_SERVICE);
        if (binder == null) throw new IllegalStateException("no " + INPUT_SERVICE + " service");
        return Class.forName(I_INPUT_MANAGER + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, binder);
    }

    /** The identifier of the (non-virtual) input device named [name], waiting up to DEVICE_WAIT_MS for it. */
    private static Object waitForDevice(Class<?> iim, Object im, String name) throws ReflectiveOperationException {
        Method getIds = iim.getMethod("getInputDeviceIds");
        Method getDevice = iim.getMethod("getInputDevice", int.class);
        Method getIdentifier = InputDevice.class.getMethod("getIdentifier");
        long deadline = SystemClock.uptimeMillis() + DEVICE_WAIT_MS;
        while (true) {
            for (int id : (int[]) getIds.invoke(im)) {
                InputDevice device = (InputDevice) getDevice.invoke(im, id);
                if (device != null && !device.isVirtual() && name.equals(device.getName())) {
                    return getIdentifier.invoke(device);
                }
            }
            if (SystemClock.uptimeMillis() >= deadline) return null;
            SystemClock.sleep(DEVICE_POLL_MS);
        }
    }

    private static String[] layoutDescriptors(Class<?> iim, Object im) throws ReflectiveOperationException {
        Object[] layouts = (Object[]) iim.getMethod("getKeyboardLayouts").invoke(im);
        String[] descriptors = new String[layouts.length];
        for (int i = 0; i < layouts.length; i++) {
            descriptors[i] = (String) layouts[i].getClass().getMethod("getDescriptor").invoke(layouts[i]);
        }
        return descriptors;
    }
}
