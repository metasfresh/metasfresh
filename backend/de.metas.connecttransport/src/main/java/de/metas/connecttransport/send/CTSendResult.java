package de.metas.connecttransport.send;

import lombok.NonNull;
import lombok.Value;

@Value
public class CTSendResult
{
	int sendId;
	@NonNull CTSelection selection;
}
