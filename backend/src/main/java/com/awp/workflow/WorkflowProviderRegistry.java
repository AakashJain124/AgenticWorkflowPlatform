package com.awp.workflow;

import org.springframework.stereotype.Component;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.Comparator;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.List;

@Component
public class WorkflowProviderRegistry {
    private final Map<String, WorkflowProvider> providers;
    public WorkflowProviderRegistry(List<WorkflowProvider> providers) {
        this.providers = providers.stream().collect(Collectors.toUnmodifiableMap(
                provider -> typeOf(provider).value(), Function.identity()));
    }
    private static ProviderType typeOf(WorkflowProvider provider) {
        ProviderType type = AnnotatedElementUtils.findMergedAnnotation(
                AopUtils.getTargetClass(provider), ProviderType.class);
        if (type == null) throw new IllegalStateException("Workflow provider is missing @ProviderType: "
                + AopUtils.getTargetClass(provider).getName());
        return type;
    }
    /** Every provider found in the code, sorted by name. */
    public List<ProviderInfo> list() {
        return providers.values().stream().map(provider -> {
            ProviderType type = typeOf(provider);
            return new ProviderInfo(type.value(), type.name().isBlank() ? type.value() : type.name(),
                    type.description(), type.exampleUrl(), type.testPath(), type.needsConnection(), type.ready());
        }).sorted(Comparator.comparing(ProviderInfo::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }
    public WorkflowProvider resolve(String providerType) {
        WorkflowProvider provider = providers.get(providerType);
        if (provider == null) throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                "Workflow provider is not configured: " + providerType);
        return provider;
    }

    public record ProviderInfo(String id, String name, String description, String exampleUrl, String testPath,
                               boolean needsConnection, boolean ready) {}
}
