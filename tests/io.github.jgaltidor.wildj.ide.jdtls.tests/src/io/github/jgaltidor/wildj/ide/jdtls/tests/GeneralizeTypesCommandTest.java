package io.github.jgaltidor.wildj.ide.jdtls.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.jdt.core.ICompilationUnit;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.jgaltidor.wildj.api.Edit;
import io.github.jgaltidor.wildj.ide.core.Selection;
import io.github.jgaltidor.wildj.ide.core.WorkspaceAnalysis;
import io.github.jgaltidor.wildj.ide.jdtls.GeneralizeTypesCommand;
import io.github.jgaltidor.wildj.ide.jdtls.Lsp;
import io.github.jgaltidor.wildj.ide.jdtls.Positions;
import io.github.jgaltidor.wildj.ide.jdtls.Request;
import io.github.jgaltidor.wildj.ide.jdtls.Response;

/**
 * The command VS Code runs, on the sample project ({@code examples/sample-project},
 * as a project with the Maven layout), in a headless workspace: the edits are
 * the core's ({@link WorkspaceAnalysis}, what Eclipse applies), at the right
 * LSP positions, with an annotation each; selections by file, folder and
 * cursor; unsaved text; errors.
 */
class GeneralizeTypesCommandTest {

    private static IJavaProject project;
    private static IFile shelter;

    @BeforeAll
    static void createProject() throws Exception {
        project = Projects.create("wildj-sample-jdtls", "src/main/java", Projects.sample());
        shelter = project.getProject().getFile("src/main/java/zoo/Shelter.java");
    }

    private static String uri(IResource resource) {
        return resource.getLocationURI().toString().replaceFirst("^file:/([^/])", "file:///$1");
    }

    private static Request request(String scope, IResource... resources) {
        Request r = new Request();
        r.scope = scope;
        for (IResource resource : resources) {
            r.uris.add(uri(resource));
        }
        return r;
    }

    /** Each edit as {@code File.java:line: old -> new}, the old text read at its range in {@code text}. */
    private static List<String> describe(Response response, String text) {
        List<String> lines = new ArrayList<>();
        Positions positions = new Positions(text);
        for (Lsp.TextDocumentEdit doc : response.edit.documentChanges) {
            for (Lsp.TextEdit e : doc.edits) {
                String old = text.substring(positions.offset(e.range.start.line, e.range.start.character),
                        positions.offset(e.range.end.line, e.range.end.character));
                String file = doc.textDocument.uri.replaceFirst(".*/", "");
                lines.add(file + ":" + (e.range.start.line + 1) + ": " + old + " -> " + e.newText);
            }
        }
        return lines;
    }

    private static final List<String> ALL = List.of(
            "Shelter.java:7: Source<Animal> -> Source<? extends Animal>",
            "Shelter.java:17: Sink<Cat> -> Sink<? super Cat>",
            "Shelter.java:22: Sink<Cat> -> Sink<? super Cat>");

    @Test
    void theWholeProjectGetsTheCoresEditsAsAWorkspaceEdit() throws Exception {
        Response response = GeneralizeTypesCommand.run(request("project", shelter), null);

        String text = new String(shelter.getContents().readAllBytes(), shelter.getCharset());
        assertEquals(List.of(), response.messages);
        assertEquals(ALL, describe(response, text));
        assertEquals(3, response.edits);
        assertEquals(1, response.files);
        assertEquals(List.of("wildj-sample-jdtls"), response.projects);
        assertEquals(Map.of(uri(shelter), GeneralizeTypesCommand.sha256(text)), response.analyzed);

        // The core's edits, as Eclipse applies them, each with its explanation as an annotation.
        List<Edit> core = WorkspaceAnalysis.rewrite(Selection.of(project), false, null).edits();
        List<Lsp.TextEdit> edits = response.edit.documentChanges.get(0).edits;
        assertEquals(core.size(), edits.size());
        for (int i = 0; i < core.size(); i++) {
            Lsp.ChangeAnnotation annotation = response.edit.changeAnnotations.get(edits.get(i).annotationId);
            assertEquals(core.get(i).explanation(), annotation.label);
            assertTrue(annotation.needsConfirmation);
            assertEquals(core.get(i).replacement(), edits.get(i).newText);
        }
        assertNull(response.edit.documentChanges.get(0).textDocument.version);
    }

    @Test
    void aFileAPackageAndASourceFolderSelectTheirTypes() throws Exception {
        String text = new String(shelter.getContents().readAllBytes(), shelter.getCharset());
        assertEquals(ALL, describe(GeneralizeTypesCommand.run(request("selection", shelter), null), text));
        assertEquals(ALL, describe(GeneralizeTypesCommand.run(
                request("selection", shelter.getParent()), null), text));
        assertEquals(ALL, describe(GeneralizeTypesCommand.run(
                request("selection", project.getProject().getFolder("src/main/java")), null), text));
        // A folder that holds a source folder: its source folders.
        assertEquals(ALL, describe(GeneralizeTypesCommand.run(
                request("selection", project.getProject().getFolder("src")), null), text));
        assertEquals(ALL, describe(GeneralizeTypesCommand.run(
                request("selection", project.getProject()), null), text));
    }

    @Test
    void theCursorSelectsTheDeclarationThere() throws Exception {
        String text = new String(shelter.getContents().readAllBytes(), shelter.getCharset());
        String line = text.lines().toList().get(21);
        Request r = request("selection", shelter);
        r.position = new Request.Cursor(21, line.indexOf("to)") + 1);

        Response response = GeneralizeTypesCommand.run(r, null);

        assertEquals(List.of("Shelter.java:22: Sink<Cat> -> Sink<? super Cat>"), describe(response, text));
    }

    @Test
    void theCursorInAMemberSelectsTheMember() throws Exception {
        String text = new String(shelter.getContents().readAllBytes(), shelter.getCharset());
        List<String> lines = text.lines().toList();
        int swapBody = lines.indexOf(lines.stream().filter(l -> l.contains("box.set(")).findFirst().orElseThrow());
        Request r = request("selection", shelter);
        r.position = new Request.Cursor(swapBody, 8);

        Response response = GeneralizeTypesCommand.run(r, null);

        assertNull(response.edit);
        assertEquals("[info: No declaration in the selection can be generalized safely.]",
                response.messages.toString());
        assertFalse(response.failed());
    }

    @Test
    void unsavedTextIsWhatIsAnalyzed() throws Exception {
        ICompilationUnit unit = (ICompilationUnit) JavaCore.create(shelter);
        unit.becomeWorkingCopy(null);
        try {
            String unsaved = "// unsaved\r\n" + unit.getSource();
            unit.getBuffer().setContents(unsaved);

            Response response = GeneralizeTypesCommand.run(request("selection", shelter), null);

            assertEquals(List.of(
                    "Shelter.java:8: Source<Animal> -> Source<? extends Animal>",
                    "Shelter.java:18: Sink<Cat> -> Sink<? super Cat>",
                    "Shelter.java:23: Sink<Cat> -> Sink<? super Cat>"), describe(response, unsaved));
            assertEquals(GeneralizeTypesCommand.sha256(unsaved), response.analyzed.get(uri(shelter)));
        } finally {
            unit.discardWorkingCopy();
        }
    }

    @Test
    void whatIsntInAProjectsSourcesIsAnError() throws Exception {
        Request r = new Request();
        r.uris.add(java.nio.file.Path.of(System.getProperty("java.io.tmpdir")).resolve("Nowhere.java").toUri()
                .toString());
        Response response = GeneralizeTypesCommand.run(r, null);
        assertTrue(response.failed());
        assertNull(response.edit);
        assertEquals("[error: Can't generalize this selection: Nowhere.java isn't in the sources of a Java project"
                + " the Java language server has imported.]", response.messages.toString());

        assertEquals("[error: Select a Java project, source folder, package or file.]",
                GeneralizeTypesCommand.run(new Request(), null).messages.toString());
    }

    /**
     * The request as jdt.ls passes the command's argument (a JSON element),
     * and the response as jdt.ls sends it (lsp4j's Gson): what VS Code's
     * extension writes and reads. The handler that jdt.ls calls
     * ({@code GeneralizeTypesHandler}) only passes them along; starting
     * jdt.ls here would need its whole runtime (m2e, Buildship), so
     * {@code vscode/}'s end-to-end test covers it.
     */
    @Test
    void theRequestAndTheResponseAreJson() throws Exception {
        JsonObject argument = new JsonObject();
        argument.addProperty("scope", "selection");
        JsonArray uris = new JsonArray();
        uris.add(uri(shelter));
        argument.add("uris", uris);
        argument.addProperty("bodies", true);

        Response result = GeneralizeTypesCommand.run(Request.of(argument), null);

        JsonElement json = JsonParser.parseString(new MessageJsonHandler(Map.of()).getGson().toJson(result));
        JsonObject edit = json.getAsJsonObject().getAsJsonObject("edit");
        JsonObject document = edit.getAsJsonArray("documentChanges").get(0).getAsJsonObject();
        assertEquals(uri(shelter), document.getAsJsonObject("textDocument").get("uri").getAsString());
        JsonObject first = document.getAsJsonArray("edits").get(0).getAsJsonObject();
        assertEquals("Source<? extends Animal>", first.get("newText").getAsString());
        assertEquals(6, first.getAsJsonObject("range").getAsJsonObject("start").get("line").getAsInt());
        String id = first.get("annotationId").getAsString();
        assertTrue(edit.getAsJsonObject("changeAnnotations").getAsJsonObject(id).get("needsConfirmation")
                .getAsBoolean());
        assertEquals(3, json.getAsJsonObject().get("edits").getAsInt());
        assertEquals(List.of(), result.messages);

        Request position = Request.of(JsonParser.parseString(
                "{\"uris\": [\"" + uri(shelter) + "\"], \"position\": {\"line\": 21, \"character\": 52}}"));
        assertEquals("selection", position.scope);
        assertEquals(21, position.position.line);
        assertEquals(52, position.position.character);
        assertFalse(position.bodies);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Request.of(JsonParser.parseString("{\"scope\": \"everything\"}")));
        assertEquals("unknown scope: everything", e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Request.of(JsonParser.parseString("[]")));
    }
}
