package de.metas.cucumber.stepdefs.connecttransport;

import de.metas.async.model.I_C_Queue_PackageProcessor;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.connecttransport.label.async.CTTourLabelPrintWorkpackageProcessor;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.picking.CTPickingReleaseService;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.order.OrderId;
import de.metas.util.Services;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.table.api.IADTableDAO;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Connect-Transport tour labels of a sales order: one per piece, each printed (archived for its label record, then queued for the printer).
 */
@RequiredArgsConstructor
public class CT_TourLabel_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IADTableDAO adTableDAO = Services.get(IADTableDAO.class);
	@NonNull private final CTPickingReleaseService pickingReleaseService = SpringContextHolder.instance.getBean(CTPickingReleaseService.class);

	@NonNull private final C_Order_StepDefData orderTable;

	/**
	 * The back office releases the sales order for picking without Connect-Transport (the process on the sales order).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT: the sales order order1 is released for picking without Connect-Transport
	 * }</pre>
	 */
	@When("^CT: the sales order (\\S+) is released for picking without Connect-Transport$")
	public void releaseForPicking(@NonNull final String orderIdentifier)
	{
		pickingReleaseService.releaseForPicking(OrderId.ofRepoId(orderTable.get(orderIdentifier).getC_Order_ID()), "cucumber");
	}

	/**
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: the sales order order1 has no printed tour labels
	 * }</pre>
	 * Meant after the label print work packages are done: see the step "no tour label print is pending".
	 */
	@Then("^CT: the sales order (\\S+) has no printed tour labels$")
	public void assertNoPrintedLabels(@NonNull final String orderIdentifier)
	{
		assertThat(getLabels(orderTable.get(orderIdentifier))).as("printed tour labels of the sales order")
				.allSatisfy(label -> assertThat(label.getCT_PrintCount()).isZero());
	}

	/**
	 * Waits until no tour label print (work package) is waiting or running, so that a following negative assertion cannot pass before a wrong
	 * print could have happened.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And after not more than 60s, CT: no tour label print is pending
	 * }</pre>
	 */
	@Then("^after not more than (\\d+)s, CT: no tour label print is pending$")
	public void assertNoPrintPending(final int timeoutSec) throws InterruptedException
	{
		StepDefUtil.tryAndWait(timeoutSec, 500, () -> queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_IsError, false)
				.addInSubQueryFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID, I_C_Queue_PackageProcessor.COLUMNNAME_C_Queue_PackageProcessor_ID,
						queryBL.createQueryBuilder(I_C_Queue_PackageProcessor.class)
								.addEqualsFilter(I_C_Queue_PackageProcessor.COLUMNNAME_Classname, CTTourLabelPrintWorkpackageProcessor.class.getName())
								.create())
				.create()
				.count() == 0);
	}

	/**
	 * Waits until the sales order has the given number of tour labels (one per piece), each printed the given number of times (the automatic print
	 * runs as a work package), then asserts distinct label IDs and, per label, the print count and as many archived prints for its label record.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then after not more than 60s, CT: the sales order order1 has 4 tour labels, each printed 1 time
	 * }</pre>
	 */
	@Then("^after not more than (\\d+)s, CT: the sales order (\\S+) has (\\d+) tour labels, each printed (\\d+) times?$")
	public void assertLabels(final int timeoutSec, @NonNull final String orderIdentifier, final int expectedLabels, final int expectedPrints) throws InterruptedException
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		StepDefUtil.tryAndWait(timeoutSec, 500, () -> {
			final List<I_CT_TourLabel> current = getLabels(order);
			return current.size() == expectedLabels && current.stream().allMatch(label -> label.getCT_PrintCount() == expectedPrints);
		});

		final List<I_CT_TourLabel> labels = getLabels(order);
		assertThat(labels).as("tour labels of the sales order").hasSize(expectedLabels);
		assertThat(labels).extracting(I_CT_TourLabel::getDocumentNo).as("label IDs").doesNotHaveDuplicates().allMatch(labelId -> labelId.startsWith("T"));

		final int labelTableId = adTableDAO.retrieveTableId(I_CT_TourLabel.Table_Name);
		for (final I_CT_TourLabel label : labels)
		{
			assertThat(label.getCT_PrintCount()).as("print count of label %s", label.getDocumentNo()).isEqualTo(expectedPrints);
			final int archives = queryBL.createQueryBuilder(I_AD_Archive.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(I_AD_Archive.COLUMNNAME_AD_Table_ID, labelTableId)
					.addEqualsFilter(I_AD_Archive.COLUMNNAME_Record_ID, label.getCT_TourLabel_ID())
					.create()
					.count();
			assertThat(archives).as("archived prints of label %s", label.getDocumentNo()).isEqualTo(expectedPrints);
		}
	}

	private List<I_CT_TourLabel> getLabels(@NonNull final I_C_Order order)
	{
		return queryBL.createQueryBuilder(I_CT_TourLabel.class)
				.addInSubQueryFilter(I_CT_TourLabel.COLUMNNAME_C_OrderLine_ID, I_C_OrderLine.COLUMNNAME_C_OrderLine_ID,
						queryBL.createQueryBuilder(I_C_OrderLine.class)
								.addEqualsFilter(I_C_OrderLine.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
								.create())
				.orderBy(I_CT_TourLabel.COLUMNNAME_CT_TourLabel_ID)
				.create()
				.list(I_CT_TourLabel.class);
	}
}
