package eu.pbg4444.nobatteryeffects;

import android.content.Context;
import android.util.Log;

import io.github.libxposed.api.XposedModule;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * ColorOS 17: removes the low battery popup, the yellow/red status bar battery and the charging and
 * low battery sounds.
 *
 * <p>Each feature is hooked on its own, so a ROM update that renames one class only disables that
 * feature. Hooks don't catch their own errors: exceptionMode=protective in module.prop makes the
 * framework log them and carry on with the stock result.
 */
public final class NoBatteryEffectsModule extends XposedModule {
    private static final String TAG = "NoBatteryEffects";

    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String BATTERY = "com.oplus.battery";

    private static final String POWER = "com.oplus.systemui.statusbar.notification.power.";
    private static final String BATTERY_VIEW_MODEL =
            "com.oplus.systemui.statusbar.pipeline.battery.ui.viewmodel"
                    + ".LocationBasedBatteryViewModel";
    private static final String SEEDLING = "com.oplus.pantanal.seedling.";

    private static final String LOW_BATTERY_CARD_ACTION =
            "pantanal.intent.business.app.system.POWER_SAVE";
    private static final String[] WARNING_COLORS = {
        "battery_progress_bar_color_save_mode", // yellow
        "battery_progress_bar_color_low_mode", // red
    };

    private boolean installed;

    @Override
    public void onPackageReady(PackageReadyParam param) {
        // Called for every package loaded into the process, and possibly more than once for each.
        if (installed) return;
        ClassLoader cl = param.getClassLoader();
        switch (param.getPackageName()) {
            case SYSTEM_UI -> {
                installed = true;
                install("low battery dialog", () -> hookLowBatteryDialog(cl));
                install("battery color", () -> hookBatteryColor(cl));
                install("battery sounds", () -> hookBatterySounds(cl));
            }
            case BATTERY -> {
                installed = true;
                install("low battery card", () -> hookLowBatteryCard(cl));
            }
            default -> {}
        }
    }

    /**
     * Builds and shows the 20/10/5/2% dialogs, or a heads-up notification in fullscreen apps.
     * Returns whether a dialog was shown.
     */
    private void hookLowBatteryDialog(ClassLoader cl) throws ReflectiveOperationException {
        Method show =
                cl.loadClass(POWER + "OplusPowerNotificationWarnings")
                        .getDeclaredMethod(
                                "showLowBatteryWarning",
                                int.class,
                                boolean.class,
                                int.class,
                                boolean.class,
                                cl.loadClass(POWER + "OplusPowerUI$BatteryHandler"));
        hook(show).intercept(chain -> false);
    }

    /**
     * Picks the battery fill color. Yellow and red are replaced with the color the view model would
     * use otherwise: the normal icon color, or the charging color while plugged in.
     */
    private void hookBatteryColor(ClassLoader cl) throws ReflectiveOperationException {
        Class<?> viewModel = cl.loadClass(BATTERY_VIEW_MODEL);
        Field context = viewModel.getDeclaredField("context");
        Field normalColor = viewModel.getDeclaredField("chargeIconColor");
        context.setAccessible(true);
        normalColor.setAccessible(true);

        Method getColor = viewModel.getDeclaredMethod("getProgressColor$default", viewModel);
        hook(getColor)
                .intercept(chain -> {
                    int color = (int) chain.proceed();
                    Object self = chain.getArg(0);
                    int normal = normalColor.getInt(self);
                    if (color == normal) return color;
                    return isWarningColor((Context) context.get(self), color) ? normal : color;
                });
    }

    private static boolean isWarningColor(Context context, int color) {
        for (String name : WARNING_COLORS) {
            int id = context.getResources().getIdentifier(name, "color", SYSTEM_UI);
            if (id != 0 && context.getColor(id) == color) return true;
        }
        return false;
    }

    /**
     * Every sound of OplusPowerUISoundUtil (charger connected, low, critically low and full
     * battery) is played by the Runnable that playPowerUISound(int) posts. The method itself is
     * small enough for ART to inline into its callers, which would skip a hook on it.
     */
    private void hookBatterySounds(ClassLoader cl) throws ReflectiveOperationException {
        Method play =
                cl.loadClass(POWER + "OplusPowerUISoundUtil$playPowerUISound$1")
                        .getDeclaredMethod("run");
        hook(play).intercept(chain -> null);
    }

    /**
     * With Fluid Cloud enabled, System UI leaves the popup to the Battery app, which shows it as a
     * card. Only starting that card is blocked: the charging card uses the same method.
     */
    private void hookLowBatteryCard(ClassLoader cl) throws ReflectiveOperationException {
        Class<?> intent = cl.loadClass(SEEDLING + "bean.SeedlingIntent");
        Method getAction = intent.getMethod("getAction");
        Method getFlag = intent.getMethod("getFlag");
        Object start =
                cl.loadClass(SEEDLING + "bean.SeedlingIntentFlagEnum").getField("START").get(null);

        Method send =
                cl.loadClass(SEEDLING + "util.SeedlingTool")
                        .getDeclaredMethod(
                                "sendSeedling",
                                Context.class,
                                intent,
                                cl.loadClass(SEEDLING + "intent.IIntentResultCallBack"));
        hook(send)
                .intercept(chain -> {
                    Object card = chain.getArg(1);
                    boolean lowBattery =
                            LOW_BATTERY_CARD_ACTION.equals(getAction.invoke(card))
                                    && getFlag.invoke(card) == start;
                    return lowBattery ? 0 : chain.proceed(); // 0: DECISION_RESULT_SUCCEED
                });
    }

    private interface Installer {
        void install() throws ReflectiveOperationException;
    }

    private void install(String feature, Installer installer) {
        try {
            installer.install();
            log(Log.INFO, TAG, feature + ": hooked");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, feature + ": not hooked, the ROM differs from 17.0.1", t);
        }
    }
}
