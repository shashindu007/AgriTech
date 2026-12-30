import { useSearchParams } from 'react-router'
import { quickPeriod, type Period } from '../components/summaryPeriod'

/**
 * What the summary shows, kept in the address (ATC-030), so Back, a reload and a saved link show the
 * same days again. Without anything in the address it is the last three months.
 */
export function useSummaryAddress(today: string) {
  const [params, setParams] = useSearchParams()
  const start = quickPeriod('quarter', today)
  // An emptied field stays empty while the farmer types; only a missing one gets the start value
  const period: Period = {
    from: params.get('from') ?? start.from,
    to: params.get('to') ?? start.to,
  }
  const crop = params.get('crop') ?? ''
  const cropId = /^[1-9]\d{0,14}$/.test(crop) ? Number(crop) : undefined

  const show = (next: Period, nextCrop: string) =>
    setParams(nextCrop ? { ...next, crop: nextCrop } : { ...next }, {
      replace: true,
      preventScrollReset: true,
    })

  return {
    period,
    cropId,
    setPeriod: (next: Period) => show(next, crop),
    setCrop: (next: string) => show(period, next),
  }
}
