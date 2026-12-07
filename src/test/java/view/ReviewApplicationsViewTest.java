package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import entity.ApplicationStatus;
import interface_adapter.review_applications.ReviewApplicationsController;
import interface_adapter.review_applications.ReviewApplicationsState;
import interface_adapter.review_applications.ReviewApplicationsViewModel;
import use_case.review_applications.ReviewApplicationsInputBoundary;
import use_case.review_applications.ReviewApplicationsInputData;

class ReviewApplicationsViewTest {

    private ReviewApplicationsViewModel viewModel;
    private ReviewApplicationsView view;
    private RecordingInteractor interactor;

    @BeforeEach
    void setUp() {
        viewModel = new ReviewApplicationsViewModel();
        view = new ReviewApplicationsView(viewModel);
        interactor = new RecordingInteractor();
        view.setReviewApplicationsController(new ReviewApplicationsController(interactor));
    }

    // ---------- Filters ----------

    @Test
    void filterButtonSendsTrimmedPetIdAndStatus() {
        petIdField().setText("  p1  ");
        statusBox().setSelectedItem("INTERVIEW");

        button("Filter").doClick();

        assertEquals(1, interactor.lists.size());
        assertEquals("p1", interactor.lists.get(0).getPetId());
        assertEquals(ApplicationStatus.INTERVIEW, interactor.lists.get(0).getStatus());
    }

    @Test
    void pressingEnterInThePetIdFieldFilters() {
        petIdField().setText("p2");

        petIdField().postActionEvent();

        assertEquals(1, interactor.lists.size());
        assertEquals("p2", interactor.lists.get(0).getPetId());
        assertNull(interactor.lists.get(0).getStatus());
    }

    @Test
    void showAllClearsTheFiltersAndReloads() {
        petIdField().setText("p1");
        statusBox().setSelectedItem("APPROVED");

        button("Show all").doClick();

        assertEquals("", petIdField().getText());
        assertEquals(ReviewApplicationsViewModel.ALL_STATUSES, statusBox().getSelectedItem());
        assertEquals("", interactor.lists.get(0).getPetId());
        assertNull(interactor.lists.get(0).getStatus());
    }

    @Test
    void statusBoxOffersEveryOption() {
        final JComboBox<?> box = statusBox();

        assertEquals(ReviewApplicationsViewModel.STATUS_OPTIONS.size(), box.getItemCount());
        assertEquals(ReviewApplicationsViewModel.ALL_STATUSES, box.getSelectedItem());
    }

    @Test
    void showingTheScreenLoadsTheLatestApplications() {
        for (ComponentListener listener : view.getComponentListeners()) {
            listener.componentShown(new ComponentEvent(view, ComponentEvent.COMPONENT_SHOWN));
        }

        assertEquals(1, interactor.lists.size());
    }

    // ---------- The list ----------

    @Test
    void listFillsTheTableAndShowsTheMessage() {
        showTwoApplications("PENDING", "APPROVED");

        final JTable table = table();
        assertEquals(2, table.getRowCount());
        assertEquals("Mochi", table.getValueAt(0, 0));
        assertEquals("Alice", table.getValueAt(0, 1));
        assertEquals("2026-11-16", table.getValueAt(0, 2));
        assertEquals("PENDING", table.getValueAt(0, 3));
        assertEquals("APPROVED", table.getValueAt(1, 3));
        assertTrue(hasLabel("Pick one"));
        assertFalse(table.isCellEditable(0, 0));
    }

    @Test
    void emptyMessageShowsABlankLabel() {
        viewModel.getState().setMessage("");
        viewModel.notifyStateChanged();

        assertTrue(hasLabel(" "));
    }

    @Test
    void refillingTheTableDoesNotOpenAnApplication() {
        showTwoApplications("PENDING", "APPROVED");
        table().setRowSelectionInterval(0, 0);
        interactor.viewed.clear();

        showTwoApplications("PENDING", "REJECTED");

        assertTrue(interactor.viewed.isEmpty());
    }

    @Test
    void statusChangeAloneRefreshesTheTable() {
        showTwoApplications("PENDING", "APPROVED");

        showTwoApplications("INTERVIEW", "APPROVED");

        assertEquals("INTERVIEW", table().getValueAt(0, 3));
        assertEquals(2, table().getRowCount());
    }

    @Test
    void newListReplacesTheOldRows() {
        showTwoApplications("PENDING", "APPROVED");
        final ReviewApplicationsState state = viewModel.getState();
        state.clearApplications();
        state.addApplication("a3", "Bean", "Carol", "2026-11-18", "PENDING");

        viewModel.notifyStateChanged();

        assertEquals(1, table().getRowCount());
        assertEquals("Bean", table().getValueAt(0, 0));
    }

    // ---------- Opening an application ----------

    @Test
    void selectingARowOpensThatApplication() {
        showTwoApplications("PENDING", "APPROVED");

        table().setRowSelectionInterval(1, 1);

        assertEquals(List.of("a2"), interactor.viewed);
    }

    @Test
    void detailsAreShownAndUpdateIsEnabled() {
        showTwoApplications("PENDING", "APPROVED");
        table().setRowSelectionInterval(0, 0);
        fillDetails(viewModel.getState());

        viewModel.notifyStateChanged();

        final String text = detailsArea().getText();
        assertTrue(text.startsWith("Pet: Mochi\nAdopter: Alice\n"));
        assertTrue(text.contains("Housing type: Apartment"));
        assertTrue(text.contains("Contact: alice@example.com"));
        assertTrue(text.endsWith("Shelter's note: Call on Friday"));
        assertEquals(0, detailsArea().getCaretPosition());
        assertTrue(button("update status").isEnabled());
        assertEquals(0, table().getSelectedRow());
    }

    @Test
    void noDetailsMeansEmptyAreaAndUpdateDisabled() {
        viewModel.getState().setDetailMessage("Application not found.");

        viewModel.notifyStateChanged();

        assertEquals("", detailsArea().getText());
        assertFalse(button("update status").isEnabled());
        assertTrue(hasLabel("Application not found."));
    }

    @Test
    void updateButtonAsksToSwitchViews() {
        fillDetails(viewModel.getState());
        viewModel.notifyStateChanged();

        button("update status").doClick();

        assertEquals(1, interactor.switches);
    }

    // ---------- Without a controller ----------

    @Test
    void withoutAControllerNothingIsSent() {
        final ReviewApplicationsViewModel bareModel = new ReviewApplicationsViewModel();
        final ReviewApplicationsView viewWithoutController = new ReviewApplicationsView(bareModel);
        bareModel.getState().addApplication("a1", "Mochi", "Alice", "2026-11-16", "PENDING");
        fillDetails(bareModel.getState());
        bareModel.notifyStateChanged();

        viewWithoutController.refresh();
        find(viewWithoutController, JTable.class, null).setRowSelectionInterval(0, 0);
        find(viewWithoutController, JButton.class, "update status").doClick();

        assertTrue(interactor.lists.isEmpty());
        assertTrue(interactor.viewed.isEmpty());
        assertEquals(0, interactor.switches);
    }

    @Test
    void viewNameMatchesTheViewModel() {
        assertEquals(ReviewApplicationsViewModel.VIEW_NAME, view.getViewName());
    }

    // ---------- Helpers ----------

    private void showTwoApplications(String firstStatus, String secondStatus) {
        final ReviewApplicationsState state = viewModel.getState();
        state.clearApplications();
        state.addApplication("a1", "Mochi", "Alice", "2026-11-16", firstStatus);
        state.addApplication("a2", "Tofu", "Bob", "2026-11-17", secondStatus);
        state.setMessage("Pick one");
        viewModel.notifyStateChanged();
    }

    private static void fillDetails(ReviewApplicationsState state) {
        state.setDetailApplicationId("a1");
        state.setDetailPetName("Mochi");
        state.setDetailAdopterName("Alice");
        state.setDetailSubmittedAt("2026-11-16");
        state.setDetailStatus("PENDING");
        state.setDetailHousingType("Apartment");
        state.setDetailPetExperience("Had a cat");
        state.setDetailHouseholdMembers("2 adults");
        state.setDetailContactInfo("alice@example.com");
        state.setDetailNote("Loves cats");
        state.setDetailAdminNote("Call on Friday");
    }

    private JTextField petIdField() {
        return find(view, JTextField.class, null);
    }

    @SuppressWarnings("unchecked")
    private JComboBox<String> statusBox() {
        return find(view, JComboBox.class, null);
    }

    private JTable table() {
        return find(view, JTable.class, null);
    }

    private JTextArea detailsArea() {
        return find(view, JTextArea.class, null);
    }

    private JButton button(String text) {
        return find(view, JButton.class, text);
    }

    private boolean hasLabel(String text) {
        for (Component component : allComponents(view)) {
            if (component instanceof JLabel && text.equals(((JLabel) component).getText())) {
                return true;
            }
        }
        return false;
    }

    private static List<Component> allComponents(Container container) {
        final List<Component> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            found.add(child);
            if (child instanceof Container) {
                found.addAll(allComponents((Container) child));
            }
        }
        return found;
    }

    private static <T> T find(Container root, Class<T> type, String buttonText) {
        for (Component component : allComponents(root)) {
            if (type.isInstance(component)
                    && (buttonText == null || buttonText.equals(((JButton) component).getText()))) {
                return type.cast(component);
            }
        }
        throw new AssertionError("component not found: " + type.getSimpleName() + " " + buttonText);
    }

    private static final class RecordingInteractor implements ReviewApplicationsInputBoundary {
        private final List<ReviewApplicationsInputData> lists = new ArrayList<>();
        private final List<String> viewed = new ArrayList<>();
        private int switches;

        @Override
        public void execute(ReviewApplicationsInputData reviewApplicationsInputData) {
            lists.add(reviewApplicationsInputData);
        }

        @Override
        public void viewApplication(String applicationId) {
            viewed.add(applicationId);
        }

        @Override
        public void switchToUpdateApplicationView() {
            switches++;
        }
    }
}
