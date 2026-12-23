package de.metas.connecttransport.send;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.util.lang.ReferenceListAwareEnum;
import de.metas.util.lang.ReferenceListAwareEnums;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import javax.annotation.Nullable;

/** Upload status of a send ({@code CT_Send.CT_SendStatus}). */
@RequiredArgsConstructor
public enum CTSendStatus implements ReferenceListAwareEnum
{
	PENDING(X_CT_Send.CT_SENDSTATUS_P),
	SENT(X_CT_Send.CT_SENDSTATUS_S),
	ERROR(X_CT_Send.CT_SENDSTATUS_E),
	/** the file was sent but no answer came in time */
	RESULT_UNKNOWN(X_CT_Send.CT_SENDSTATUS_U),
	/** rejected for good, not retried */
	REJECTED(X_CT_Send.CT_SENDSTATUS_R);

	private static final ReferenceListAwareEnums.ValuesIndex<CTSendStatus> index = ReferenceListAwareEnums.index(values());

	@Getter
	@NonNull private final String code;

	@JsonCreator
	public static CTSendStatus ofCode(@NonNull final String code) {return index.ofCode(code);}

	@Nullable
	public static CTSendStatus ofNullableCode(@Nullable final String code) {return index.ofNullableCode(code);}

	@JsonValue
	public String toJson() {return code;}

	public boolean isPending() {return this == PENDING;}

	public boolean isResultUnknown() {return this == RESULT_UNKNOWN;}

	/** errored (retried) or rejected for good */
	public boolean isFailed() {return this == ERROR || this == REJECTED;}
}
