package de.metas.frontend_testing.wfnode;

import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_AD_WF_Node;

/**
 * Sets {@code AD_WF_Node.IsActive} / {@code PP_AlwaysAvailableToUser} / {@code PP_Activity_Type} through the model, so the workflow caches are reset
 * (unlike a SQL update), and returns the previous values so a spec can restore them.
 */
@Builder
public class SetWFNodeFlagsCommand
{
	@NonNull private final WFNodeFlagsRepository repository = new WFNodeFlagsRepository();
	@NonNull private final JsonSetWFNodeFlagsRequest request;

	public JsonSetWFNodeFlagsResponse execute()
	{
		final I_AD_WF_Node node = repository.getById(request.getAdWfNodeId());
		if (node == null)
		{
			throw new AdempiereException("AD_WF_Node not found: " + request.getAdWfNodeId());
		}

		final JsonSetWFNodeFlagsResponse previous = JsonSetWFNodeFlagsResponse.builder()
				.adWfNodeId(node.getAD_WF_Node_ID())
				.isActive(node.isActive())
				.alwaysAvailableToUser(node.getPP_AlwaysAvailableToUser())
				.activityType(node.getPP_Activity_Type())
				.build();

		if (request.getIsActive() != null)
		{
			node.setIsActive(request.getIsActive());
		}
		if (request.getAlwaysAvailableToUser() != null)
		{
			node.setPP_AlwaysAvailableToUser(StringUtils.trimBlankToNull(request.getAlwaysAvailableToUser()));
		}
		if (request.getActivityType() != null)
		{
			node.setPP_Activity_Type(StringUtils.trimBlankToNull(request.getActivityType()));
		}
		repository.save(node);

		return previous;
	}
}
