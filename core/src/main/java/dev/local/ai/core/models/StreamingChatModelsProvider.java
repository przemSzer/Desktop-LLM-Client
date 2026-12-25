package dev.local.ai.core.models;

import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.model.anthropic.AnthropicChatRequestParameters;
import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiStreamingChatModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.local.ai.core.connections.AnthropicConnection;
import dev.local.ai.core.connections.GoogleConnection;
import dev.local.ai.core.connections.OllamaConnection;
import dev.local.ai.core.connections.OpenAICompatibleConnection;
import dev.local.ai.core.connections.OpenAIConnection;
import dev.local.ai.core.models.anthropic.LogAnthropicCacheInfo;
import dev.local.ai.core.models.openai.OpenAiPromptCaching;

import java.time.Duration;

public class StreamingChatModelsProvider {

    public StreamingChatModel createStreamingChatModel(LLMInfoAndConnection modelInfo) {
        switch (modelInfo.connection()) {
            case OllamaConnection _ -> {
                return ollamaChatModel(modelInfo);
            }
            case OpenAIConnection _ -> {
                return openAIChatModel(modelInfo);
            }
            case OpenAICompatibleConnection _ -> {
                return openAICompatibleChatModel(modelInfo);
            }
            case GoogleConnection _ -> {
                return googleGeminiChatModel(modelInfo);
            }
            case AnthropicConnection _ -> {
                return anthropicChatModel(modelInfo);
            }
            default ->
                    throw new IllegalArgumentException("Unsupported connection type: " + modelInfo.connection().getClass());
        }    
    }

    private StreamingChatModel openAIChatModel(LLMInfoAndConnection modelInfo) {
        var openAIConnection = (OpenAIConnection) modelInfo.connection();
        var modelName = modelInfo.modelInfo().name();
        var builder = OpenAiStreamingChatModel
            .builder()
            .apiKey(openAIConnection.apiKey())
            .modelName(modelName)
            .reasoningEffort("none")
            .timeout(Duration.ofMinutes(5));
        var promptCacheOptions = OpenAiPromptCaching.forChat(modelName);
        if (promptCacheOptions != null) {
            builder.promptCacheOptions(promptCacheOptions);
        }
        return builder.build();
    }

    private StreamingChatModel openAICompatibleChatModel(LLMInfoAndConnection modelInfo) {
        var connection = (OpenAICompatibleConnection) modelInfo.connection();
        var builder = OpenAiStreamingChatModel
            .builder()
            .baseUrl(connection.baseUrl())
            .modelName(modelInfo.modelInfo().id())
            .returnThinking(true)
            .timeout(Duration.ofMinutes(15));
        var apiKey = connection.apiKeyOrNull();
        if (apiKey != null) {
            builder.apiKey(apiKey);
        }
        return builder.build();
    }

    private StreamingChatModel ollamaChatModel(LLMInfoAndConnection modelInfo) {
        var ollamaConnection = (OllamaConnection) modelInfo.connection();
        var httpClientBuilder = HttpClientBuilderLoader.loadHttpClientBuilder()
            .readTimeout(Duration.ofSeconds(20))
            .connectTimeout(Duration.ofMinutes(20));
        return OllamaStreamingChatModel
            .builder()
            .baseUrl(ollamaConnection.baseUrl())
            .logRequests(true)
            .logResponses(true)
            .truncate(false)
            .modelName(modelInfo.modelInfo().name())
            .think(true)
            .returnThinking(true)
            .httpClientBuilder(httpClientBuilder)
            .timeout(Duration.ofMinutes(20))
            .build();
    }

    private StreamingChatModel googleGeminiChatModel(LLMInfoAndConnection modelInfo) {
        var googleConnection = (GoogleConnection) modelInfo.connection();
        return GoogleAiGeminiStreamingChatModel
            .builder()
            .apiKey(googleConnection.apiKey())
            .modelName(modelInfo.modelInfo().id())
            .timeout(Duration.ofMinutes(5))
            .build();
    }

    private StreamingChatModel anthropicChatModel(LLMInfoAndConnection modelInfo) {
        var anthropicConnection = (AnthropicConnection) modelInfo.connection();
        return AnthropicStreamingChatModel
            .builder()
            .cacheSystemMessages(true)
            .cacheTools(true)
            .cacheAutomatically(true)
            .cacheTtl(AnthropicChatRequestParameters.CACHE_TTL_1H)
            .apiKey(anthropicConnection.apiKey())
            .modelName(modelInfo.modelInfo().id())
            .returnThinking(true)
            .timeout(Duration.ofMinutes(5))
                //TODO: brak limitu jak ogarnąć?
            .maxTokens(10 * 1024)
            .listeners(new LogAnthropicCacheInfo())
            .build();
    }

}
