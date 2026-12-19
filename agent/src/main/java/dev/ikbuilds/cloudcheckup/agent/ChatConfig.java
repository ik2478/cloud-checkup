package dev.ikbuilds.cloudcheckup.agent;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration
class ChatConfig {

    /**
     * A ChatClient that uses the model configured in application.yml (Bedrock Converse)
     * and every tool the MCP tools service advertises. The MCP client starter
     * registers those tools as a ToolCallbackProvider bean.
     */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder,
                          ToolCallbackProvider mcpTools,
                          @Value("classpath:prompts/system.st") Resource systemPrompt) {
        return builder
                .defaultSystem(systemPrompt)
                .defaultToolCallbacks(mcpTools)
                .build();
    }
}
