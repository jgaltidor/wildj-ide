package io.github.jgaltidor.wildj.ide.ui;

import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jface.dialogs.IDialogSettings;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.layout.GridLayoutFactory;
import org.eclipse.ltk.ui.refactoring.UserInputWizardPage;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.ui.PlatformUI;
import org.osgi.framework.FrameworkUtil;

import io.github.jgaltidor.wildj.ide.core.Declaration;
import io.github.jgaltidor.wildj.ide.core.GeneralizeTypesRefactoring;

/**
 * The wizard's first page: what will be analyzed, and whether to analyze
 * method bodies too. The choice is remembered for the next time.
 *
 * <p>No option for private members: wildj takes {@code allPrivate} but doesn't
 * use it yet (to decide in wildj first).
 */
final class OptionsPage extends UserInputWizardPage {

    static final String SECTION = "GeneralizeTypesWizard";
    static final String BODIES = "bodies";

    private final GeneralizeTypesRefactoring refactoring;

    OptionsPage(GeneralizeTypesRefactoring refactoring) {
        super("options");
        this.refactoring = refactoring;
    }

    @Override
    public void createControl(Composite parent) {
        Composite page = new Composite(parent, SWT.NONE);
        GridLayoutFactory.swtDefaults().applyTo(page);

        Label what = new Label(page, SWT.WRAP);
        what.setText(description());
        GridDataFactory.fillDefaults().grab(true, false).hint(450, SWT.DEFAULT).applyTo(what);

        IDialogSettings settings = settings();
        Button bodies = new Button(page, SWT.CHECK);
        bodies.setText("&Analyze method bodies");
        bodies.setSelection(settings.getBoolean(BODIES));
        refactoring.setBodies(bodies.getSelection());
        bodies.addListener(SWT.Selection, e -> {
            refactoring.setBodies(bodies.getSelection());
            settings.put(BODIES, bodies.getSelection());
        });
        GridDataFactory.fillDefaults().indent(0, 10).applyTo(bodies);

        Label bodiesHelp = new Label(page, SWT.WRAP);
        bodiesHelp.setText("Also infer from how method bodies use their parameters and variables, not only"
                + " from signatures. It can find more wildcards, and takes longer.");
        GridDataFactory.fillDefaults().grab(true, false).hint(450, SWT.DEFAULT).indent(20, 0).applyTo(bodiesHelp);

        setControl(page);
        setPageComplete(true);
    }

    private String description() {
        Declaration declaration = refactoring.selection() == null ? null : refactoring.selection().declaration();
        String target;
        if (declaration != null) {
            target = "Generalizes " + declaration.describe()
                    + ", and the declarations its value flows to, which must change with it. ";
        } else if (refactoring.elements().size() == 1 && refactoring.elements().get(0) instanceof IJavaProject p) {
            target = "Generalizes the declarations in the project '" + p.getElementName() + "'. ";
        } else {
            target = "Generalizes the declarations in the selection, and the declarations their values flow to,"
                    + " which must change with them. ";
        }
        return target + whatItDoes();
    }

    private String whatItDoes() {
        String project = "'" + refactoring.elements().get(0).getJavaProject().getElementName() + "'";
        return "Adds or generalizes wildcards (? extends, ? super, ?) where that makes declarations more reusable"
                + " without breaking compilation. Workspace projects that depend on " + project
                + " are analyzed too, so that no use of a changed declaration breaks. The next page shows each"
                + " edit and why it is safe.";
    }

    private static IDialogSettings settings() {
        IDialogSettings plugin = PlatformUI.getDialogSettingsProvider(FrameworkUtil.getBundle(OptionsPage.class))
                .getDialogSettings();
        IDialogSettings section = plugin.getSection(SECTION);
        return section != null ? section : plugin.addNewSection(SECTION);
    }
}
