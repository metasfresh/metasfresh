import React, { useMemo, useState } from 'react';
import PropTypes from 'prop-types';
import * as CompleteStatus from '../../../constants/CompleteStatus';
import ButtonWithIndicator from '../../../components/buttons/ButtonWithIndicator';
import UnpickPanel from './unpick/UnpickPanel';
import ButtonQuantityProp from '../../../components/buttons/ButtonQuantityProp';
import {
  pickingJobsListLocation,
  pickingLineScanScreenLocation,
  pickingLineScreenLocation,
  pickingScanScreenLocation,
} from '../../../routes/picking';
import { getLinesArrayFromActivity, isAnonymousPickHUsOnTheFly } from '../../../reducers/wfProcesses';
import {
  getCurrentPickFromHUQRCode,
  isAllowPickingAnyHUOnHeaderLevel,
  isQuickPackAllAllowed,
  isUserEditable as isUserEditableFunc,
} from '../../../utils/picking';
import { useMobileNavigation } from '../../../hooks/useMobileNavigation';
import { NEXT_PickingJob } from './PickLineScanScreen';
import SelectCurrentLUTUButtons from './SelectCurrentLUTUButtons';
import { PICK_ON_THE_FLY_QRCODE } from './PickConfig';
import {
  computeCatchWeightsArrayForLine,
  formatCatchWeightToHumanReadableStr,
} from '../../../reducers/wfProcesses/picking/catch_weight';
import { isCurrentTargetEligibleForActivityAndLine } from '../../../reducers/wfProcesses/picking/isCurrentTargetEligibleForLine';
import { BarcodeScannerButton } from '../../../components/BarcodeScannerButton';
import { usePickProductsScan } from './PickProductsScanScreen';
import { useDispatch } from 'react-redux';
import { forgetCUEntry } from '../../../apps/picking/redux/PickingActions';
import { postPickAll } from '../../../api/picking';
import { updateWFProcess } from '../../../actions/WorkflowActions';
import { toastErrorFromObj } from '../../../utils/toast';
import { trl } from '../../../utils/translations';
import { useApplicationInfo, useApplicationInfoParameters } from '../../../reducers/applications';
import { usePickingJobQtyAvailable } from './usePickingJobQtyAvailable';
import { QtyAvailableStatus } from '../../../constants/QtyAvailableStatus';

export const COMPONENTTYPE_PickProducts = 'picking/pickProducts';

const PickProductsActivity = ({ applicationId, wfProcessId, activityId, activity }) => {
  const history = useMobileNavigation();
  const dispatch = useDispatch();

  const { isShowQtyAvailableForLines } = useApplicationInfoParameters({ applicationId });
  const isQuickPackAllAllowedForJob = isQuickPackAllAllowed({ activity });
  const { actions } = useApplicationInfo({ applicationId });
  const isAllowUnpickItem = (actions ?? []).includes('unpickItem');
  const qtyAvailable = usePickingJobQtyAvailable({
    wfProcessId,
    enabled: isShowQtyAvailableForLines || isQuickPackAllAllowedForJob,
  });
  const isShowQuickPackAllButton =
    isQuickPackAllAllowedForJob && qtyAvailable?.status === QtyAvailableStatus.FULLY_AVAILABLE;

  const { onBarcodeScanned } = usePickProductsScan({ applicationId, wfProcessId, activityId });

  const [isUnpicking, setUnpicking] = useState(false);

  const isUserEditable = isUserEditableFunc({ activity });
  const isAllowPickingAnyHU = isAllowPickingAnyHUOnHeaderLevel({ activity });

  const lines = useMemo(() => getLinesArrayFromActivity(activity), [activity]);
  const groupedLines = useMemo(() => groupLinesByDisplayKey([...lines]), [lines]);

  const isAnyLinePicked = lines.some((line) => line.qtyPicked > 0);
  const firstLineId = lines[0]?.pickingLineId;

  const onScanButtonClick = () => {
    history.push(pickingScanScreenLocation({ applicationId, wfProcessId, activityId }));
  };
  const onLineButtonClick = useLineButtonClickHandler({ applicationId, wfProcessId, activity, history, dispatch });

  const isAtLeastOneReadOnlyLine = (groupedLines) => {
    if (!isUserEditable) return false;
    return groupedLines.some((lines) => lines.some((line) => isLineReadOnly({ activity, line })));
  };

  if (isUnpicking) {
    return (
      <UnpickPanel
        wfProcessId={wfProcessId}
        activityId={activityId}
        lineId={firstLineId}
        onClose={() => setUnpicking(false)}
      />
    );
  }

  return (
    <div className="mt-5">
      <SelectCurrentLUTUButtons
        applicationId={applicationId}
        wfProcessId={wfProcessId}
        activityId={activityId}
        isUserEditable={isUserEditable}
      />
      <br />

      {isUserEditable && isAllowUnpickItem && (
        <ButtonWithIndicator
          testId="unpick-item-button"
          captionKey="activities.picking.unpick.unpickItemBtn"
          disabled={!isAnyLinePicked}
          onClick={() => setUnpicking(true)}
        />
      )}

      {isAllowPickingAnyHU && (
        <BarcodeScannerButton
          captionKey="activities.picking.scanQRCode"
          disabled={isAtLeastOneReadOnlyLine(groupedLines)}
          onClick={onScanButtonClick}
          enableScanning={true}
          onBarcodeScanned={onBarcodeScanned}
        />
      )}
      {groupedLines &&
        groupedLines.map((group, groupIndex) => {
          const getDisplayLines = (lines) => {
            return lines.map((line, lineIndex) => {
              const lineId = line.pickingLineId;
              const { uom, qtyToPick, qtyPicked } = line;
              const qtyPickedCatchWeight = computeCatchWeightsArrayForLine({ line });
              const qtyPickedCatchWeightStr = formatCatchWeightToHumanReadableStr(qtyPickedCatchWeight);
              const lineQtyAvailable = isShowQtyAvailableForLines ? qtyAvailable?.lines?.[lineId] : null;

              return (
                <ButtonWithIndicator
                  id={`line-${groupIndex}-${lineIndex}-button`}
                  testId={`line-${groupIndex}-${lineIndex}-button`}
                  key={lineId}
                  caption={line.caption}
                  completeStatus={line.completeStatus || CompleteStatus.NOT_STARTED}
                  disabled={!isUserEditable || isLineReadOnly({ activity, line })}
                  onClick={() => onLineButtonClick({ line })}
                >
                  <ButtonQuantityProp
                    uom={uom}
                    qtyTarget={qtyToPick}
                    qtyCurrent={qtyPicked}
                    qtyCurrentCatchWeight={qtyPickedCatchWeightStr}
                    applicationId={applicationId}
                    qtyAvailable={lineQtyAvailable?.qtyAvailableToPick}
                    qtyAvailableUom={lineQtyAvailable?.uom}
                  />
                </ButtonWithIndicator>
              );
            });
          };

          return (
            <React.Fragment key={groupIndex}>
              {getDisplayLines(group)}
              {groupIndex !== groupedLines.length - 1 && <br />}
            </React.Fragment>
          );
        })}

      {isShowQuickPackAllButton && (
        <ButtonWithIndicator
          testId={'pickAll-button'}
          caption={trl('activities.picking.pickAll')}
          onClick={() => {
            return postPickAll({ wfProcessId })
              .then((wfProcess) => dispatch(updateWFProcess({ wfProcess })))
              .then(() => history.push(pickingJobsListLocation({ applicationId })))
              .catch(toastErrorFromObj);
          }}
        />
      )}
    </div>
  );
};

PickProductsActivity.propTypes = {
  applicationId: PropTypes.string.isRequired,
  wfProcessId: PropTypes.string.isRequired,
  activityId: PropTypes.string.isRequired,
  activity: PropTypes.object.isRequired,
};

export default PickProductsActivity;

//
//
//
//
//

const isLineReadOnly = ({ activity, line }) => {
  return !isCurrentTargetEligibleForActivityAndLine({ activity, line });
};

//
//
//
//
//

const groupLinesByDisplayKey = (lines) => {
  lines.sort((a, b) => (a?.sortingIndex ?? 0) - (b.sortingIndex ?? 0));
  let currentGroupKey = undefined;
  const groups = [];
  let currentGroup = [];

  for (const line of lines) {
    if (currentGroupKey === undefined) {
      currentGroupKey = line.displayGroupKey;
    }
    if (currentGroupKey !== line.displayGroupKey) {
      groups.push([...currentGroup]);
      currentGroupKey = line.displayGroupKey;
      currentGroup = [line];
    } else {
      currentGroup.push(line);
    }
  }
  groups.push([...currentGroup]);

  return groups;
};

//
//
//
//
//

// @VisibleForTesting
export const useLineButtonClickHandler = ({ applicationId, wfProcessId, activity, history, dispatch }) => {
  const { activityId } = activity;
  const allowAnonymousPickHUsOnTheFly = isAnonymousPickHUsOnTheFly({ activity });

  return ({ line }) => {
    const { pickingLineId: lineId, qtyPicked } = line;

    // every way into the line's scan screen starts a new round: nothing is remembered from the last one
    const startNewRound = () => dispatch(forgetCUEntry({ wfProcessId, activityId }));

    const pickFromHUQRCode = getCurrentPickFromHUQRCode({ activity });
    if (qtyPicked <= 0 && pickFromHUQRCode) {
      startNewRound();
      history.push(
        pickingLineScanScreenLocation({
          applicationId,
          wfProcessId,
          activityId,
          lineId,
          qrCode: pickFromHUQRCode,
          next: NEXT_PickingJob,
        })
      );
    } else if (qtyPicked <= 0 && allowAnonymousPickHUsOnTheFly) {
      startNewRound();
      history.push(
        pickingLineScanScreenLocation({
          applicationId,
          wfProcessId,
          activityId,
          lineId,
          qrCode: PICK_ON_THE_FLY_QRCODE,
          next: NEXT_PickingJob,
        })
      );
    } else {
      history.push(pickingLineScreenLocation({ applicationId, wfProcessId, activityId, lineId }));
    }
  };
};
