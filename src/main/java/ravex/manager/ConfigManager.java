package ravex.manager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ravex.mcwrapper.MinecraftWrapper;

import ravex.modules.Module;
import ravex.parameter.Parameter;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

public class ConfigManager {
    public static final ConfigManager INSTANCE = new ConfigManager();
    private final File configDir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private ConfigManager() {
        File baseDir = null;
        try {
            baseDir = MinecraftWrapper.getWrapper().getRaw().gameDirectory;
        } catch (Throwable ignored) {}

        if (baseDir == null) {
            baseDir = new File(".");
        }
        configDir = new File(baseDir, "RaveX/configs");
        if (!configDir.exists()) {
            configDir.mkdirs();
        }
    }

    private static final java.util.concurrent.ExecutorService CONFIG_IO =
        java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "RaveX-ConfigIO");
            t.setDaemon(true);
            return t;
        });

    public boolean save(String name) {
        try {
            File file = new File(configDir, name + ".json");
            writeRoot(file, buildRoot(), name);
            return true;
        } catch (Exception e) {
            ravex.RaveX.LOGGER.error("[ConfigManager] Failed to save config: " + name, e);
            return false;
        }
    }

    // json built and written off the render thread
    public void saveAsync(String name) {
        CONFIG_IO.execute(() -> {
            try {
                File file = new File(configDir, name + ".json");
                JsonObject root = buildRoot();
                writeRoot(file, root, name);
            } catch (Exception e) {
                ravex.RaveX.LOGGER.error("[ConfigManager] Failed to save config: " + name, e);
            }
        });
    }

    private void writeRoot(File file, JsonObject root, String name) {
        try (FileWriter writer = new FileWriter(file)) {
            gson.toJson(root, writer);
        } catch (Exception e) {
            ravex.RaveX.LOGGER.error("[ConfigManager] Failed to write config: " + name, e);
        }
    }

    private JsonObject buildRoot() {
        JsonObject root = new JsonObject();

            for (Module m : ModuleManager.INSTANCE.getModules()) {
                JsonObject modObj = new JsonObject();
                modObj.addProperty("enabled", m.getEnabled());
                modObj.addProperty("keybind", m.getKeyBind());

                JsonObject paramsObj = new JsonObject();
                for (Parameter<?> p : m.getParameters()) {
                    if (p instanceof ravex.parameter.ActionParameter) continue;
                    if (p instanceof ravex.parameter.GroupParameter) continue;
                    if (p instanceof ravex.parameter.ColorParameter cp) {
                        paramsObj.addProperty(p.getName(), String.valueOf(cp.getStoredValue()));
                        paramsObj.addProperty(p.getName() + "_themeSync", cp.isThemeSync());
                        paramsObj.addProperty(p.getName() + "_rainbow", cp.isRainbow());
                    } else {
                        paramsObj.addProperty(p.getName(), String.valueOf(p.getValue()));
                    }
                }
                modObj.add("parameters", paramsObj);

                JsonObject extraObj = new JsonObject();
                m.saveExtra(extraObj);
                if (extraObj.size() > 0) {
                    modObj.add("extra", extraObj);
                }
                root.add(m.getName(), modObj);
            }

            JsonObject hudRoot = new JsonObject();
            for (Module hm : ModuleManager.INSTANCE.getHudModules()) {
                JsonObject hudObj = new JsonObject();
                hudObj.addProperty("enabled", hm.getEnabled());
                hudObj.addProperty("x", hm.getTargetX());
                hudObj.addProperty("y", hm.getTargetY());
                hudObj.addProperty("scale", hm.getUserScale());

                JsonObject paramsObj = new JsonObject();
                for (Parameter<?> p : hm.getParameters()) {
                    if (p instanceof ravex.parameter.ActionParameter) continue;
                    if (p instanceof ravex.parameter.GroupParameter) continue;
                    if (p instanceof ravex.parameter.ColorParameter cp) {
                        paramsObj.addProperty(p.getName(), String.valueOf(cp.getStoredValue()));
                        paramsObj.addProperty(p.getName() + "_themeSync", cp.isThemeSync());
                        paramsObj.addProperty(p.getName() + "_rainbow", cp.isRainbow());
                    } else {
                        paramsObj.addProperty(p.getName(), String.valueOf(p.getValue()));
                    }
                }
                hudObj.add("parameters", paramsObj);
                hudRoot.add(hm.getName(), hudObj);
            }
            root.add("hud_modules", hudRoot);
        return root;
    }

    public boolean load(String name) {
        try {
            File file = new File(configDir, name + ".json");
            if (!file.exists()) return false;

            JsonObject root;
            try (FileReader reader = new FileReader(file)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }

            // autoReplant was renamed, carry old settings over
            if (root.has("AutoReplant") && !root.has("AutoFarm")) {
                root.add("AutoFarm", root.get("AutoReplant"));
            }
            if (root.has("ChinaHat") && !root.has("Hat")) {
                root.add("Hat", root.get("ChinaHat"));
            }
            if (root.has("FastStairs") && !root.has("FastClimb")) {
                root.add("FastClimb", root.get("FastStairs"));
            }

            for (Module m : ModuleManager.INSTANCE.getModules()) {
                if (root.has(m.getName())) {
                    JsonObject modObj = root.getAsJsonObject(m.getName());
                    if (modObj.has("enabled")) {
                        m.setEnabled(modObj.get("enabled").getAsBoolean());
                    }
                    if (modObj.has("keybind")) {
                        m.setKeyBind(modObj.get("keybind").getAsInt());
                    }

                    if (modObj.has("parameters")) {
                        JsonObject paramsObj = modObj.getAsJsonObject("parameters");
                        for (Parameter<?> p : m.getParameters()) {
                            if (p instanceof ravex.parameter.GroupParameter) continue;
                            String key = p.getName();
                            if (!paramsObj.has(key)) {
                                for (String k : paramsObj.keySet()) {
                                    if (k.replace(" ", "").equals(key)) {
                                        key = k;
                                        break;
                                    }
                                }
                            }
                            if (paramsObj.has(key)) {
                                String valStr = paramsObj.get(key).getAsString();
                                setParameterValueRaw(p, valStr);
                            }
                            if (p instanceof ravex.parameter.ColorParameter cp) {
                                loadColorExtras(paramsObj, cp);
                            }
                        }
                    }

                    if (modObj.has("extra")) {
                        m.loadExtra(modObj.getAsJsonObject("extra"));
                    }
                }
            }

            if (root.has("hud_modules")) {
                JsonObject hudRoot = root.getAsJsonObject("hud_modules");
                for (Module hm : ModuleManager.INSTANCE.getHudModules()) {
                    if (hudRoot.has(hm.getName())) {
                        JsonObject hudObj = hudRoot.getAsJsonObject(hm.getName());
                        if (hudObj.has("enabled")) {
                            hm.setEnabled(hudObj.get("enabled").getAsBoolean());
                        }
                        if (hudObj.has("x")) {
                            hm.setX(hudObj.get("x").getAsInt());
                            hm.setHudPositionCustomized(true);
                        }
                        if (hudObj.has("y")) {
                            hm.setY(hudObj.get("y").getAsInt());
                            hm.setHudPositionCustomized(true);
                        }
                        if (hudObj.has("scale")) {
                            hm.setUserScale(hudObj.get("scale").getAsFloat());
                        }

                        if (hudObj.has("parameters")) {
                            JsonObject paramsObj = hudObj.getAsJsonObject("parameters");
                            for (Parameter<?> p : hm.getParameters()) {
                                if (p instanceof ravex.parameter.GroupParameter) continue;
                                String key = p.getName();
                                if (!paramsObj.has(key)) {
                                    for (String k : paramsObj.keySet()) {
                                        if (k.replace(" ", "").equals(key)) {
                                            key = k;
                                            break;
                                        }
                                    }
                                }
                                if (paramsObj.has(key)) {
                                    String valStr = paramsObj.get(key).getAsString();
                                    setParameterValueRaw(p, valStr);
                                }
                                if (p instanceof ravex.parameter.ColorParameter cp) {
                                    loadColorExtras(paramsObj, cp);
                                }
                            }
                        }
                    }
                }
            }
            return true;
        } catch (Exception e) {
            ravex.RaveX.LOGGER.error("[ConfigManager] Failed to load config: " + name, e);
            return false;
        }
    }

    private void loadColorExtras(JsonObject paramsObj, ravex.parameter.ColorParameter cp) {
        Boolean themeSync = readJsonBool(paramsObj, cp.getName() + "_themeSync");
        if (themeSync != null) cp.setThemeSync(themeSync);
        Boolean rainbow = readJsonBool(paramsObj, cp.getName() + "_rainbow");
        if (rainbow != null) cp.setRainbow(rainbow);
    }

    private Boolean readJsonBool(JsonObject obj, String key) {
        String actualKey = key;
        if (!obj.has(key)) {
            for (String k : obj.keySet()) {
                if (k.replace(" ", "").equals(key)) {
                    actualKey = k;
                    break;
                }
            }
        }
        if (!obj.has(actualKey)) return null;
        try {
            return obj.get(actualKey).getAsBoolean();
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private void setParameterValueRaw(Parameter<?> p, String valStr) {
        try {
            if (p.getValue() instanceof Boolean) {
                ((Parameter<Boolean>) p).setValue(Boolean.parseBoolean(valStr));
            } else if (p.getValue() instanceof Double) {
                ((Parameter<Double>) p).setValue(Double.parseDouble(valStr));
            } else if (p.getValue() instanceof Integer) {
                ((Parameter<Integer>) p).setValue(Integer.parseInt(valStr));
            } else if (p.getValue() instanceof String) {
                ((Parameter<String>) p).setValue(valStr);
            }
        } catch (Exception ignored) {}
    }

    public List<String> list() {
        List<String> list = new ArrayList<>();
        File[] files = configDir.listFiles((dir, name) -> name.endsWith(".json"));
        if (files != null) {
            for (File f : files) {
                list.add(f.getName().substring(0, f.getName().length() - 5));
            }
        }
        return list;
    }

    public boolean delete(String name) {
        File file = new File(configDir, name + ".json");
        if (file.exists()) {
            return file.delete();
        }
        return false;
    }
}
