package net.bbsmc.cninit.client;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class BbsmcCnInitClient implements ClientModInitializer {
    public static final String MODID = "bbsmc-cn-init";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
    public static final Gson GSON = new Gson();
    public static final Gson GSON_PRETTY = new GsonBuilder().setPrettyPrinting().create();

    private static boolean configLoaded = false;
    private static boolean userAgreement = false;
    private static List<String> languagePacks = new ArrayList<>();
    private static JsonObject modpackJson = null;
    private static File configFile = null;

    @Override
    public void onInitializeClient() {
        Config.load();

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    public static void writeJsonToFile(File file, JsonObject json) throws Exception {
        try (OutputStreamWriter writer = new OutputStreamWriter(Files.newOutputStream(file.toPath()), StandardCharsets.UTF_8)) {
            GSON_PRETTY.toJson(json, writer);
        }
    }

    public static void markAgreed() {
        userAgreement = true;
    }

    public static Screen interceptScreen() {
        if (userAgreement) {
            return null;
        }
        if (!configLoaded) {
            loadConfig();
        }
        if (userAgreement) {
            return null;
        }
        return new LocalizationNoticeScreen(modpackJson, languagePacks, configFile);
    }

    public static void setupLanguageAndPacks(MinecraftClient mc, List<String> packs) {
        String currentLang = mc.getLanguageManager().getLanguage();
        String targetLang = "zh_cn";
        boolean languageChanged = false;
        if (!targetLang.equals(currentLang)) {
            LOGGER.info("Current language is '{}', switching to zh_cn", currentLang);
            mc.getLanguageManager().setLanguage(targetLang);
            mc.options.language = targetLang;
            mc.options.write();
            LOGGER.info("Language set to '{}'", targetLang);
            languageChanged = true;
        }

        boolean packsChanged = false;
        if (!packs.isEmpty()) {
            File resourcePacksDir = new File(mc.runDirectory, "resourcepacks");
            ResourcePackManager packRepository = mc.getResourcePackManager();
            packRepository.scanPacks();

            List<String> packsToEnable = new ArrayList<>();
            for (String packName : packs) {
                File packFile = new File(resourcePacksDir, packName);
                String packId = "file/" + packName;
                if (packFile.exists() && packRepository.getProfile(packId) != null) {
                    packsToEnable.add(packId);
                } else {
                    LOGGER.warn("Resource pack not found: {}", packName);
                }
            }

            if (!packsToEnable.isEmpty()) {
                // 用 getEnabledProfiles() 拿到有序 Collection（getEnabledIds 返回 ImmutableSet 无序）
                List<String> selected = new ArrayList<>();
                for (ResourcePackProfile p : packRepository.getEnabledProfiles()) {
                    selected.add(p.getId());
                }

                // 顺序由 PackRepositoryMixin 在加载前排好，这里只管汉化包没启用的情况。
                // 只是顺序不对时不重载：大整合包重载一遍要多占几 GB 内存，会卡死在标题界面
                if (!selected.containsAll(packsToEnable)) {
                    for (String packId : packsToEnable) {
                        selected.remove(packId);
                    }
                    selected.addAll(packsToEnable);
                    packRepository.setEnabledProfiles(selected);
                    packsChanged = true;
                    LOGGER.info("Enabled resource packs: {}", packsToEnable);
                } else {
                    LOGGER.debug("Resource packs already enabled, skipping reload");
                }
            }
        }

        if (languageChanged || packsChanged) {
            mc.reloadResources();
        }
    }

    /**
     * 把汉化包挪到列表末尾（末尾 = 最高优先级，FallbackResourceManager 从末尾向前查找资源）。
     * 用户点过"继续"、或者列表里没有汉化包时原样返回。
     */
    public static List<ResourcePackProfile> promoteLanguagePacks(List<ResourcePackProfile> selected) {
        loadConfig();
        if (userAgreement || languagePacks.isEmpty()) return selected;

        List<ResourcePackProfile> promoted = new ArrayList<>();
        for (String packName : languagePacks) {
            for (ResourcePackProfile p : selected) {
                if (p.getId().equals("file/" + packName)) promoted.add(p);
            }
        }
        if (promoted.isEmpty()) return selected;

        List<ResourcePackProfile> result = new ArrayList<>(selected);
        result.removeAll(promoted);
        result.addAll(promoted);
        return ImmutableList.copyOf(result);
    }

    private static synchronized void loadConfig() {
        if (configLoaded) {
            return;
        }
        configLoaded = true;

        configFile = new File(FabricLoader.getInstance().getGameDir().toFile(), "config/modpack_info.json");
        if (!configFile.exists()) {
            LOGGER.debug("modpack_info.json not found, skipping auto setup");
            userAgreement = true;
            return;
        }

        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(configFile), StandardCharsets.UTF_8)) {
            modpackJson = GSON.fromJson(reader, JsonObject.class);

            if (modpackJson.has("user_agreement")) {
                userAgreement = modpackJson.get("user_agreement").getAsBoolean();
            }

            JsonArray packsArray = modpackJson.getAsJsonArray("language_packs");
            if (packsArray != null) {
                for (int i = 0; i < packsArray.size(); i++) {
                    languagePacks.add(packsArray.get(i).getAsString());
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to read modpack_info.json", e);
            userAgreement = true;
        }

    }

    private void onClientTick(MinecraftClient mc) {
        if (configLoaded) {
            return;
        }

        if (mc.currentScreen == null && mc.world == null) {
            return;
        }

        loadConfig();
    }
}
