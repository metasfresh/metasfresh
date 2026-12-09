import React, { useCallback, useEffect, useRef } from 'react';
import { closePickingTarget, setTUPickingTargetFromGrai, useAvailablePickingTargets } from '../../../api/picking';
import ButtonWithIndicator from '../../../components/buttons/ButtonWithIndicator';
import { updateWFProcess } from '../../../actions/WorkflowActions';
import { useDispatch } from 'react-redux';
import Spinner from '../../../components/Spinner';
import { useCurrentPickingTargetInfo } from '../../../reducers/wfProcesses/picking/useCurrentPickTarget';
import { updateHeaderEntry } from '../../../actions/HeaderActions';
import { trl } from '../../../utils/translations';
import PropTypes from 'prop-types';
import { useScreenDefinition } from '../../../hooks/useScreenDefinition';
import { useMobileNavigation } from '../../../hooks/useMobileNavigation';
import { PickingTargetType } from '../../../constants/PickingTargetType';
import { pickingJobOrLineLocation } from '../../../routes/picking';
import BarcodeScannerComponent from '../../../components/BarcodeScannerComponent';
import { parseGraiFromRawInput } from '../../../utils/grai';
import { extractUserFriendlyErrorMessageFromAxiosError, toastError } from '../../../utils/toast';
import * as uiTrace from '../../../utils/ui_trace';
import { useSearchParams } from '../../../hooks/useSearchParams';

const GRAI_DEBOUNCE_MILLIS = 1500;

/**
 * Leaves the screen once the target is chosen (or closed): back to where the picker came from ("Weitere TU" on the scan screen:
 * `returnTo` is that screen, so the scan and the count kept there are still in front of him), else the screen's back location.
 */
// @VisibleForTesting
export const leaveSelectTargetScreen = ({ history, returnTo }) => {
  if (returnTo) {
    history.goTo(returnTo);
  } else {
    history.goBack();
  }
};

export const SelectPickTargetScreen = () => {
  const { history, url, wfProcessId, activityId, lineId, type } = useScreenDefinition({
    screenId: 'SelectPickTargetScreen',
    back: pickingJobOrLineLocation,
  });

  const [urlParams] = useSearchParams();
  const returnTo = urlParams.get('returnTo');

  const { currentTarget, closePickingTarget } = useCurrentTarget({ wfProcessId, activityId, lineId, type });

  useHeaderUpdate({ url, currentTarget });

  const onCloseTargetClicked = async () => {
    // On success leave the screen; on a server rejection (e.g. the carrier-advise consistency guard rejecting a
    // parcel with two distinct manual carriers) stay on the screen and surface the error, instead of swallowing
    // it — the same way completing the job surfaces it. See mobile-webui CLAUDE.md "API Error Surfacing".
    closePickingTarget()
      .then(() => leaveSelectTargetScreen({ history, returnTo }))
      .catch((axiosError) => {
        uiTrace.trace({
          eventName: 'closePickingTargetFailed',
          httpStatus: axiosError?.response?.status ?? null,
          axiosCode: axiosError?.code ?? null,
          isNetworkFailure: !axiosError?.response,
          message: extractUserFriendlyErrorMessageFromAxiosError({ axiosError }),
        });
        toastError({ axiosError });
      });
  };

  return (
    <div className="section pt-2" data-testid="select-pick-target-content">
      {currentTarget && (
        <ButtonWithIndicator captionKey="activities.picking.pickingTarget.CloseTarget" onClick={onCloseTargetClicked} />
      )}
      {!currentTarget && <NewTargets wfProcessId={wfProcessId} lineId={lineId} type={type} returnTo={returnTo} />}
    </div>
  );
};

//
//
//--------------------------------------------------------------------------
//
//

const NewTargets = ({ wfProcessId, lineId, type, returnTo }) => {
  const dispatch = useDispatch();
  const history = useMobileNavigation();

  const { isTargetsLoading, targets, graiScanEnabled, setPickingTarget } = useAvailablePickingTargets({
    wfProcessId,
    lineId,
    type,
  });

  const onSelectTargetClicked = async (target) => {
    setPickingTarget({ target })
      .then((wfProcess) => dispatch(updateWFProcess({ wfProcess })))
      .then(() => leaveSelectTargetScreen({ history, returnTo })); // go back to Picking Job, or to the scan screen
  };

  const onGraiScanned = useGraiScanner({ wfProcessId, lineId, dispatch, history, returnTo });

  return (
    <>
      {graiScanEnabled && <GraiScanPanel onGraiScanned={onGraiScanned} />}
      {isTargetsLoading && <Spinner />}
      {targets?.map((target, index) => {
        return (
          <ButtonWithIndicator
            key={index}
            caption={target.caption}
            onClick={() => onSelectTargetClicked(target)}
            additionalCssClass={target.default ? 'green-border-button' : undefined}
          />
        );
      })}
    </>
  );
};
NewTargets.propTypes = {
  wfProcessId: PropTypes.string.isRequired,
  lineId: PropTypes.string,
  type: PropTypes.string.isRequired,
  returnTo: PropTypes.string,
};

//
//
//--------------------------------------------------------------------------
//
//

/**
 * Hook that returns an `onGraiScanned(rawString)` callback implementing the
 * debounce + exactly-one-distinct logic required by REQUIREMENTS §3.
 *
 * Accumulates distinct parsed GRAIs for GRAI_DEBOUNCE_MILLIS after the last
 * scan.  When the timer fires:
 *   - exactly one distinct GRAI → POST to the pick-target endpoint and navigate back
 *   - two or more distinct GRAIs → toast error (i18n key: activities.picking.graiScan.multipleScanned), no list
 * Identical repeated scans are deduplicated (count as one distinct value).
 */
const useGraiScanner = ({ wfProcessId, lineId, dispatch, history, returnTo }) => {
  const pendingGraisRef = useRef(new Set());
  const debounceTimerRef = useRef(null);

  const fireDebounced = useCallback(() => {
    const distinctGrais = [...pendingGraisRef.current];
    pendingGraisRef.current = new Set();
    debounceTimerRef.current = null;

    if (distinctGrais.length === 0) return;

    if (distinctGrais.length >= 2) {
      toastError({ plainMessage: trl('activities.picking.graiScan.multipleScanned') });
      return;
    }

    // Exactly one distinct GRAI
    const graiString = distinctGrais[0];
    setTUPickingTargetFromGrai({ wfProcessId, lineId, graiString })
      .then((wfProcess) => dispatch(updateWFProcess({ wfProcess })))
      .then(() => leaveSelectTargetScreen({ history, returnTo }))
      .catch((axiosError) => toastError({ axiosError }));
  }, [wfProcessId, lineId, dispatch, history, returnTo]);

  const fireDebouncedRef = useRef(fireDebounced);
  useEffect(() => {
    fireDebouncedRef.current = fireDebounced;
  }, [fireDebounced]);

  const onGraiScanned = useCallback((rawString) => {
    const grai = parseGraiFromRawInput(rawString);
    if (!grai) return; // unparseable scans are ignored at this level; the scanner component handles beep/error

    pendingGraisRef.current.add(grai);

    if (debounceTimerRef.current) {
      clearTimeout(debounceTimerRef.current);
    }
    debounceTimerRef.current = setTimeout(() => fireDebouncedRef.current(), GRAI_DEBOUNCE_MILLIS);
  }, []);

  useEffect(() => {
    return () => {
      if (debounceTimerRef.current) {
        clearTimeout(debounceTimerRef.current);
      }
    };
  }, []);

  return onGraiScanned;
};

//
//
//--------------------------------------------------------------------------
//
//

/**
 * Renders the live GRAI scanner (camera + RFID-as-keyboard).
 * No tap required — the scanner runs continuously from mount.
 */
const GraiScanPanel = ({ onGraiScanned }) => {
  const onResolvedResult = useCallback(
    (resolvedResult) => {
      onGraiScanned(resolvedResult.scannedBarcode);
    },
    [onGraiScanned]
  );

  return <BarcodeScannerComponent onResolvedResult={onResolvedResult} testId="grai-scan-input" />;
};

GraiScanPanel.propTypes = {
  onGraiScanned: PropTypes.func.isRequired,
};

//
//
//--------------------------------------------------------------------------
//
//

const useHeaderUpdate = ({ url, currentTarget }) => {
  const dispatch = useDispatch();

  const currentTargetCaption = currentTarget?.caption;

  useEffect(() => {
    dispatch(
      updateHeaderEntry({
        location: url,
        caption: trl('activities.picking.pickingTarget.Select'),
        values: [
          {
            caption: trl('activities.picking.pickingTarget.Current'),
            value: currentTargetCaption,
            hidden: !currentTargetCaption,
          },
        ],
      })
    );
  }, [url, currentTargetCaption]);
};

//
//
//--------------------------------------------------------------------------
//
//

const useCurrentTarget = ({ wfProcessId, activityId, lineId, type }) => {
  const dispatch = useDispatch();
  const { luPickingTarget, tuPickingTarget } = useCurrentPickingTargetInfo({ wfProcessId, activityId, lineId });

  return {
    currentTarget: type === PickingTargetType.TU ? tuPickingTarget : luPickingTarget,
    closePickingTarget: () => {
      return closePickingTarget({ wfProcessId, lineId, type }).then((wfProcess) =>
        dispatch(updateWFProcess({ wfProcess }))
      );
    },
  };
};
