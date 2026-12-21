package com.omnexa.gawamo;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.core.io.FileSystemResource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

/** Check the JSON wire shapes without including a credential or body in failure messages. */
final class IdentityContract {
    private static final JsonMapper JSON=JsonMapper.builder().build();
    private static final JsonNode SPEC=spec();
    private static final Map<String,Map<String,Set<Integer>>> ASSERTIONS=new TreeMap<>();

    private static JsonNode spec() {
        var yaml=new YamlMapFactoryBean();
        yaml.setResources(new FileSystemResource("../../contracts/openapi.yaml"));
        return JSON.valueToTree(yaml.getObject());
    }

    static void verifyRoutes(RequestMappingHandlerMapping handlers) {
        var documented=new TreeSet<String>();
        var implemented=new TreeSet<String>();
        var paths=SPEC.path("paths");
        for (String route:paths.propertyNames()) {
            for (String method:paths.path(route).propertyNames()) {
                if (paths.path(route).path(method).has("operationId")) {
                    documented.add(method.toUpperCase(Locale.ROOT)+" /api/v1"+route);
                    ASSERTIONS.computeIfAbsent(paths.path(route).path(method).get("operationId").asString(), key -> new TreeMap<>());
                }
            }
        }
        for (var mapping:handlers.getHandlerMethods().keySet()) {
            for (String route:mapping.getPatternValues()) {
                if (!route.startsWith("/api/v1/")) continue;
                var methods=mapping.getMethodsCondition().getMethods();
                assertThat(methods).as(route).isNotEmpty();
                for (var method:methods) implemented.add(method+" "+route);
            }
        }
        assertThat(implemented).containsExactlyElementsOf(documented);
        System.out.println("Matched Spring and OpenAPI operations: "+documented.size());
    }

    private static JsonNode resolve(JsonNode schema) {
        return schema.has("$ref") ? SPEC.at(schema.get("$ref").asString().substring(1)) : schema;
    }

    private static JsonNode operation(String method,String path) {
        String route=path.split("[?]")[0].replaceAll("/[0-9a-f-]{36}(?=/|$)","/{id}");
        JsonNode operation=SPEC.path("paths").path(route).path(method.toLowerCase(Locale.ROOT));
        assertThat(operation.has("operationId")).as("%s %s",method,route).isTrue();
        return operation;
    }

    static synchronized void verified(String scenario,String method,String path,int status) {
        String id=operation(method,path).get("operationId").asString();
        ASSERTIONS.computeIfAbsent(id, key -> new TreeMap<>())
                .computeIfAbsent(scenario, key -> new TreeSet<>()).add(status);
    }

    static void writeEvidence() throws java.io.IOException {
        JSON.writerWithDefaultPrettyPrinter().writeValue(java.nio.file.Path.of("target","contract-assertions.json").toFile(),ASSERTIONS);
    }

    static void check(String method,String path,byte[] submitted,int status,byte[] response,String mediaType) {
        JsonNode operation=operation(method,path);
        String operationId=operation.get("operationId").asString();
        if (submitted.length>0 && status<400) {
            shape("input",operation.at("/requestBody/content/application~1json/schema"),JSON.readTree(submitted));
        }
        String code=status>=400 ? status/100+"XX" : String.valueOf(status);
        JsonNode result=resolve(operation.path("responses").path(code));
        assertThat(result.isMissingNode()).as("%s response %s",operationId,code).isFalse();
        if (status==204) {
            assertThat(response.length).isZero();
        } else {
            JsonNode schema=result.path("content").path(mediaType.split(";")[0]).path("schema");
            assertThat(schema.isMissingNode()).as("%s content type",operationId).isFalse();
            if (!schema.path("format").asString("").equals("binary")) shape("output",schema,JSON.readTree(response));
        }
    }

    private static void shape(String path,JsonNode ref,JsonNode body) {
        JsonNode schema=resolve(ref);
        if (schema.has("oneOf")) {
            int matches=0;
            for (var option:schema.get("oneOf")) {
                try { shape(path,option,body); matches++; }
                catch (AssertionError mismatch) { continue; }
            }
            assertThat(matches).as("%s oneOf",path).isEqualTo(1);
            return;
        }
        if (schema.has("enum")) {
            boolean known=false;
            for (var allowed:schema.get("enum")) known|=allowed.equals(body);
            assertThat(known).as("%s enum",path).isTrue();
        }
        JsonNode type=schema.path("type");
        String actual=body.isObject()?"object":body.isArray()?"array":body.isString()?"string":
                body.isIntegralNumber()?"integer":body.isNumber()?"number":body.isBoolean()?"boolean":"null";
        if (type.isArray()) {
            boolean found=false;
            for (var item:type) found|=item.asString().equals(actual);
            assertThat(found).as("%s type",path).isTrue();
        } else assertThat(actual).as("%s type",path).isEqualTo(type.asString());
        if (body.isObject()) {
            for (var key:schema.path("required"))
                assertThat(body.has(key.asString())).as("%s.%s required",path,key.asString()).isTrue();
            for (var field:body.propertyNames()) {
                var property=schema.path("properties").path(field);
                assertThat(property.isMissingNode()).as("%s.%s declared",path,field).isFalse();
                shape(path+"."+field,property,body.get(field));
            }
        } else if (body.isArray()) {
            for (var element:body) shape(path+"[]",schema.path("items"),element);
        }
    }
}
