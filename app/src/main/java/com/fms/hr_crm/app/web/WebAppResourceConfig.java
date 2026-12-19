package com.fms.hr_crm.app.web;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;

/**
 * Serves the built React web app (hr-frontend/dist) from {@code app.web.dir}, so one container answers both the
 * pages and the API on one origin. Set only in the Docker image; empty (the default) means the web app is hosted
 * elsewhere (Vite dev server locally). Controllers always win over these handlers, so API routes are unaffected.
 * Any other path with no file behind it gets index.html, because React Router owns the page URLs.
 */
@Configuration
@ConditionalOnExpression("!'${app.web.dir:}'.isBlank()")
@Slf4j
public class WebAppResourceConfig implements WebMvcConfigurer {

    private final String location;

    public WebAppResourceConfig(@Value("${app.web.dir}") String dir) {
        this.location = "file:" + (dir.endsWith("/") ? dir : dir + "/");
        log.info("Serving the web app from {}", dir);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Vite puts a content hash in every asset name, so assets can be cached for a year.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(location + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        // index.html and the other top-level files must be re-checked, so a new deploy shows up at once.
        registry.addResourceHandler("/**")
                .addResourceLocations(location)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new SpaFallbackResolver());
    }

    /** The resource handler ignores an empty path, so the site root is forwarded to index.html explicitly. */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    /** Returns the file if it exists, else index.html for web app pages, else nothing (a 404 for backend paths). */
    static class SpaFallbackResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            Resource requested = location.createRelative(resourcePath);
            if (requested.exists() && requested.isReadable() && !(requested instanceof FileSystemResource f && f.getFile().isDirectory())) {
                return requested;
            }
            if (WebAppPaths.isBackendPath("/" + resourcePath)) {
                return null;
            }
            Resource index = location.createRelative("index.html");
            return index.exists() ? index : null;
        }
    }
}
