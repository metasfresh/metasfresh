package de.metas.connecttransport.label.process;

import de.metas.connecttransport.label.CTTourLabelService;
import de.metas.order.OrderId;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.Param;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.util.StringUtils;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

import javax.annotation.Nullable;

/**
 * Reprints the tour labels of the selected sales order with their label IDs (back office); with a label number ({@code CT_TourLabelNo}, e.g. scanned
 * from a damaged label) only that one label. Offered for orders on a stop with a tour assignment of Connect-Transport.
 */
public class C_Order_CT_ReprintTourLabels extends JavaProcess implements IProcessPrecondition
{
	private static final String PARAM_CT_TourLabelNo = "CT_TourLabelNo";

	@NonNull private final CTTourLabelService tourLabelService = SpringContextHolder.instance.getBean(CTTourLabelService.class);

	@Param(parameterName = PARAM_CT_TourLabelNo)
	@Nullable private String labelNo;

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable(@NonNull final IProcessPreconditionsContext context)
	{
		if (context.isNoSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}
		if (!context.isSingleSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNotSingleSelection();
		}
		final OrderId orderId = OrderId.ofRepoIdOrNull(context.getSingleSelectedRecordId());
		if (orderId == null || !tourLabelService.hasLabels(orderId))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason("the order is on no stop with a tour assignment of Connect-Transport");
		}
		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		tourLabelService.reprintOrder(OrderId.ofRepoId(getRecord_ID()), StringUtils.trimBlankToNull(labelNo));
		return MSG_OK;
	}
}
