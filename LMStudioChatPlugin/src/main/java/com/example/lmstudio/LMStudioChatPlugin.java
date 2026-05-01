package com.example.lmstudio;

import org.bukkit.plugin.java.JavaPlugin;

public class LMStudioChatPlugin extends JavaPlugin {

    private LMStudioClient aiClient;

    @Override
    public void onEnable() {
        // Save default config.yml if it doesn't exist
        saveDefaultConfig();

        String url = getConfig().getString("lmstudio.url", "http://127.0.0.1:1234/v1/chat/completions");
        String model = getConfig().getString("lmstudio.model", "qwen2.5-7b-instruct");
        String systemPrompt = getConfig().getString("assistant.system_prompt", "You are a helpful Minecraft server assistant.");
        String trigger = getConfig().getString("assistant.trigger", "@ai");

        aiClient = new LMStudioClient(url, model, systemPrompt);

        getServer().getPluginManager().registerEvents(new ChatListener(this, trigger), this);

        getLogger().info("LMStudioChatPlugin enabled. Trigger prefix is: " + trigger);
    }

    @Override
    public void onDisable() {
        getLogger().info("LMStudioChatPlugin disabled.");
    }

    public LMStudioClient getAiClient() {
        return aiClient;
    }
}
