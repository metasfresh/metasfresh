package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.i18n.AdMessageKey;
import de.metas.order.OrderId;
import de.metas.picking.workflow.handlers.PickingMobileApplication;
import de.metas.picking.workflow.PickingWFProcessStartParams;
import de.metas.workflow.rest_api.controller.v2.WorkflowRestController;
import de.metas.workflow.rest_api.controller.v2.json.JsonLaunchersQuery;
import de.metas.workflow.rest_api.controller.v2.json.JsonWFProcessStartRequest;
import de.metas.workflow.rest_api.controller.v2.json.JsonWorkflowLauncher;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.api.Params;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Order;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The picking gate of Connect-Transport as the picker sees it: the job list of mobile picking and the start of a picking job.
 */
@RequiredArgsConstructor
public class CT_Picking_StepDef
{
	@NonNull private final WorkflowRestController workflowRestController = SpringContextHolder.instance.getBean(WorkflowRestController.class);

	@NonNull private final C_Order_StepDefData orderTable;

	/**
	 * Asserts whether the job list of mobile picking offers the sales order (one launcher found by its document number) or not.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: mobile picking does not offer the sales order order1
	 * Then CT: mobile picking offers the sales order order1
	 * }</pre>
	 */
	@Then("^CT: mobile picking (offers|does not offer) the sales order (\\S+)$")
	public void assertOffered(@NonNull final String offers, @NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		final ImmutableList<JsonWorkflowLauncher> launchersOrNull = workflowRestController.getLaunchers(
						JsonLaunchersQuery.builder()
								.applicationId(PickingMobileApplication.APPLICATION_ID)
								.filterByDocumentNo(order.getDocumentNo())
								.build())
				.getLaunchers();
		final ImmutableList<JsonWorkflowLauncher> launchers = launchersOrNull != null ? launchersOrNull : ImmutableList.of();

		assertThat(launchers)
				.as("picking job launchers of sales order %s", order.getDocumentNo())
				.hasSize("offers".equals(offers) ? 1 : 0);
	}

	/**
	 * Starts a picking job for the sales order through the mobile UI's start endpoint, with launcher parameters made up from the order (sales order and
	 * delivery address, no schedule IDs; a launcher of the job list also names the order's schedules): the picker's list may be older than the order's
	 * state. Asserts that the start fails with the given AD_Message, naming the order number.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then CT: starting a picking job for the sales order order1 is refused with de.metas.connecttransport.OrderNotReleasedForPicking
	 * }</pre>
	 */
	@Then("^CT: starting a picking job for the sales order (\\S+) is refused with (\\S+)$")
	public void startRefused(@NonNull final String orderIdentifier, @NonNull final String messageKey)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);
		final Params params = PickingWFProcessStartParams.builder()
				.aggregationType(PickingJobAggregationType.SALES_ORDER)
				.salesOrderId(OrderId.ofRepoId(order.getC_Order_ID()))
				.deliveryBPLocationId(BPartnerLocationId.ofRepoId(order.getC_BPartner_ID(), order.getC_BPartner_Location_ID()))
				.build()
				.toParams();
		final Map<String, Object> wfParameters = new HashMap<>();
		params.getParameterNames().forEach(name -> {
			final Object value = params.getParameterAsObject(name);
			if (value != null)
			{
				wfParameters.put(name, value);
			}
		});
		wfParameters.put(JsonWFProcessStartRequest.PARAM_ApplicationId, PickingMobileApplication.APPLICATION_ID.getAsString());

		final AdempiereException refusal = StepDefUtil.assertThrowsWithAdMessage(
				() -> workflowRestController.start(JsonWFProcessStartRequest.builder().wfParameters(wfParameters).build()),
				AdMessageKey.of(messageKey));
		assertThat(refusal.getMessage()).as("refusal names the order").contains(order.getDocumentNo());
	}
}
