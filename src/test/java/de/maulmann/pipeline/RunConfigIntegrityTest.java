package de.maulmann.pipeline;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Verifies that Maven exec-maven-plugin definitions and shared IntelliJ IDEA run configurations
 * remain valid after package refactors and always carry Java 27 preview flags where required.
 */
@DisplayName("Maven & IDEA Run Configuration Integrity Guard")
class RunConfigIntegrityTest {

    private static final Path POM_XML = Paths.get("pom.xml");
    private static final Path RUN_CONFIG_DIR = Paths.get(".idea/runConfigurations");
    private static final String EXEC_JAVA_PREFIX = "exec:java@";

    @Test
    @DisplayName("pom.xml exec-maven-plugin main classes exist and expose main(String[])")
    void pomExecMainClassesExistWithMainMethod() throws Exception {
        Document pom = parseXml(POM_XML);
        Element execPlugin = findExecMavenPlugin(pom);
        assertNotNull(execPlugin, "pom.xml must declare exec-maven-plugin");

        List<String> mainClasses = new ArrayList<>();
        String defaultMainClass = findDirectChildText(execPlugin, "configuration", "mainClass");
        if (defaultMainClass != null && !defaultMainClass.isBlank()) {
            mainClasses.add(defaultMainClass.trim());
        }

        Map<String, String> executions = extractExecutions(execPlugin);
        assertFalse(executions.isEmpty(), "exec-maven-plugin should declare named executions");
        mainClasses.addAll(executions.values());

        for (String className : mainClasses) {
            assertValidMainClass(className, "pom.xml");
        }
    }

    @Test
    @DisplayName(".idea/runConfigurations files match pom executions, main classes, and JVM flags")
    void ideaRunConfigurationsAreValidAndConsistent() throws Exception {
        assertTrue(Files.isDirectory(RUN_CONFIG_DIR), ".idea/runConfigurations directory must exist");

        Map<String, String> pomExecutions = extractExecutions(findExecMavenPlugin(parseXml(POM_XML)));
        List<Path> configFiles;
        try (Stream<Path> files = Files.list(RUN_CONFIG_DIR)) {
            configFiles = files.filter(p -> p.getFileName().toString().endsWith(".xml"))
                    .sorted()
                    .toList();
        }
        assertFalse(configFiles.isEmpty(), "Expected at least one shared IDEA run configuration");

        for (Path configFile : configFiles) {
            Document doc = parseXml(configFile);
            Element config = firstElement(doc, "configuration");
            assertNotNull(config, configFile + " must define a <configuration> element");

            String type = config.getAttribute("type");
            if ("MavenRunConfiguration".equals(type)) {
                assertValidMavenConfig(configFile, config, pomExecutions);
            } else if ("Application".equals(type) || "JUnit".equals(type)) {
                assertValidJvmConfig(configFile, config);
            }
        }
    }

    private static void assertValidMavenConfig(
            Path configFile, Element config, Map<String, String> pomExecutions) {
        String jreName = findOptionValue(config, "jreName");
        assertEquals(
                "#USE_PROJECT_JDK",
                jreName,
                configFile + " Maven config should use jreName=\"#USE_PROJECT_JDK\"");

        String vmOptions = findOptionValue(config, "vmOptions");
        assertNotNull(vmOptions, configFile + " Maven config must explicitly set vmOptions (IDEA ignores .mvn/jvm.config)");
        assertTrue(
                vmOptions.contains("--enable-preview"),
                configFile + " Maven vmOptions must include --enable-preview");
        assertTrue(
                vmOptions.contains("--enable-native-access=ALL-UNNAMED"),
                configFile + " Maven vmOptions must include --enable-native-access=ALL-UNNAMED");

        String workingDir = findOptionValue(config, "workingDirPath");
        assertEquals(
                "$PROJECT_DIR$",
                workingDir,
                configFile + " Maven config should use workingDirPath=\"$PROJECT_DIR$\"");

        List<String> goals = extractMavenGoals(config);
        assertFalse(goals.isEmpty(), configFile + " Maven config must declare at least one goal");

        for (String goal : goals) {
            if (goal.startsWith(EXEC_JAVA_PREFIX)) {
                String executionId = goal.substring(EXEC_JAVA_PREFIX.length());
                assertTrue(
                        pomExecutions.containsKey(executionId),
                        configFile
                                + " references exec:java@"
                                + executionId
                                + " which is missing from pom.xml ("
                                + pomExecutions.keySet()
                                + ")");
            }
        }
    }

    private static void assertValidJvmConfig(Path configFile, Element config) throws Exception {
        String vmParams = findOptionValue(config, "VM_PARAMETERS");
        assertNotNull(vmParams, configFile + " must set VM_PARAMETERS for Java 27 preview support");
        assertTrue(
                vmParams.contains("--enable-preview"),
                configFile + " VM_PARAMETERS must include --enable-preview");

        String mainClass = findOptionValue(config, "MAIN_CLASS_NAME");
        if (mainClass != null && !mainClass.isBlank()) {
            assertValidMainClass(mainClass.trim(), configFile.toString());
        }
    }

    private static void assertValidMainClass(String className, String source) throws Exception {
        Class<?> clazz = Class.forName(className, false, RunConfigIntegrityTest.class.getClassLoader());
        Method main = clazz.getMethod("main", String[].class);
        assertTrue(
                Modifier.isPublic(main.getModifiers()) && Modifier.isStatic(main.getModifiers()),
                source + " class " + className + ".main(String[]) must be public static");
    }

    private static Document parseXml(Path xmlPath) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        try (var in = Files.newInputStream(xmlPath)) {
            Document doc = builder.parse(in);
            doc.getDocumentElement().normalize();
            return doc;
        }
    }

    private static Element findExecMavenPlugin(Document pom) {
        NodeList plugins = pom.getElementsByTagName("plugin");
        for (int i = 0; i < plugins.getLength(); i++) {
            Element plugin = (Element) plugins.item(i);
            String artifactId = findChildText(plugin, "artifactId");
            if ("exec-maven-plugin".equals(artifactId)) {
                return plugin;
            }
        }
        return null;
    }

    private static Map<String, String> extractExecutions(Element execPlugin) {
        Map<String, String> result = new LinkedHashMap<>();
        if (execPlugin == null) {
            return result;
        }
        NodeList executions = execPlugin.getElementsByTagName("execution");
        for (int i = 0; i < executions.getLength(); i++) {
            Element execution = (Element) executions.item(i);
            String id = findChildText(execution, "id");
            String mainClass = findDirectChildText(execution, "configuration", "mainClass");
            if (id != null && mainClass != null) {
                result.put(id.trim(), mainClass.trim());
            }
        }
        return result;
    }

    private static List<String> extractMavenGoals(Element config) {
        List<String> goals = new ArrayList<>();
        NodeList options = config.getElementsByTagName("option");
        for (int i = 0; i < options.getLength(); i++) {
            Element opt = (Element) options.item(i);
            if ("goals".equals(opt.getAttribute("name"))) {
                NodeList goalOptions = opt.getElementsByTagName("option");
                for (int j = 0; j < goalOptions.getLength(); j++) {
                    String val = ((Element) goalOptions.item(j)).getAttribute("value");
                    if (val != null && !val.isBlank()) {
                        goals.add(val.trim());
                    }
                }
            }
        }
        return goals;
    }

    private static String findOptionValue(Element root, String optionName) {
        NodeList options = root.getElementsByTagName("option");
        for (int i = 0; i < options.getLength(); i++) {
            Element opt = (Element) options.item(i);
            if (optionName.equals(opt.getAttribute("name"))) {
                return opt.getAttribute("value");
            }
        }
        return null;
    }

    private static Element firstElement(Document doc, String tagName) {
        NodeList list = doc.getElementsByTagName(tagName);
        return list.getLength() > 0 ? (Element) list.item(0) : null;
    }

    private static String findChildText(Element parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element el && tagName.equals(el.getTagName())) {
                return el.getTextContent();
            }
        }
        return null;
    }

    private static String findDirectChildText(Element parent, String nestedTag, String leafTag) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element el && nestedTag.equals(el.getTagName())) {
                return findChildText(el, leafTag);
            }
        }
        return null;
    }
}
