package de.metas.connecttransport.label.interceptor;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.label.CTTourLabelService;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inout.ShipmentScheduleId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * A picking job started: after its commit, the tour labels of the Connect-Transport stops of its shipment schedules print (see
 * {@link CTTourLabelService#onPickingStarted}). A job's lines are created when it starts.
 */
@Interceptor(I_M_Picking_Job_Line.class)
@Component
@RequiredArgsConstructor
public class M_Picking_Job_Line_CTTourLabel
{
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final CTTourLabelService tourLabelService;
	@NonNull private final CTIssueReporter issueReporter;

	@ModelChange(timings = ModelValidator.TYPE_AFTER_NEW)
	public void onPickingStarted(@NonNull final I_M_Picking_Job_Line line)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(line.getM_ShipmentSchedule_ID());
		if (scheduleId == null)
		{
			return;
		}
		// one call per transaction, after its commit: the job's lines and the schedules' plannings are then readable by the label print
		trxManager.accumulateAndProcessAfterCommit(
				M_Picking_Job_Line_CTTourLabel.class.getName(),
				ImmutableList.of(scheduleId),
				this::onPickingStartedAfterCommit);
	}

	/** Never throws: the picking job is started (committed); a failure is an issue for support, the labels can be printed by hand. */
	private void onPickingStartedAfterCommit(@NonNull final List<ShipmentScheduleId> scheduleIds)
	{
		try
		{
			tourLabelService.onPickingStarted(ImmutableSet.copyOf(scheduleIds));
		}
		catch (final Exception ex)
		{
			issueReporter.report(M_Picking_Job_Line_CTTourLabel.class, "tour labels at picking start of schedules " + scheduleIds + ": " + AdempiereException.extractMessage(ex));
		}
	}
}
