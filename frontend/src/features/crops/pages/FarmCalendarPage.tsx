import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Chip, PageHeader, Select } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { useCropCycles, type CropCycle } from '../api/queries'
import { useTimeline, type Timeline } from '../api/timelineQueries'
import {
  FIRST_MONTH,
  LAST_MONTH,
  addMonths,
  firstDayOf,
  formatMonth,
  lastDayOf,
  monthOf,
  weeksOf,
} from '../components/calendarDays'
import { MonthGrid } from '../components/MonthGrid'
import { ReminderEditor } from '../components/ReminderEditor'
import { TimelineList } from '../components/TimelineList'
import { keyOf } from '../components/timelineText'
import { useCalendarAddress } from '../hooks/useCalendarAddress'
import styles from './FarmCalendarPage.module.css'

/** The days to load: whole weeks for the month view, and also the next month for "coming up". */
function daysToLoad(view: 'list' | 'month', month: string, today: string) {
  if (view === 'month') {
    const weeks = weeksOf(month)
    return { from: weeks[0][0], to: weeks[weeks.length - 1][6] }
  }
  const last = month === monthOf(today) ? addMonths(month, 1) : month
  return { from: firstDayOf(month), to: lastDayOf(last) }
}

/**
 * The farm calendar (ATC-024): dates, work, harvests and reminders of all crops or one, as a list
 * or a month. The server shows each farmer only their own. Records are changed on their own pages;
 * only a reminder can be added here.
 */
export function FarmCalendarPage() {
  const { t, i18n } = useTranslation(['timeline', 'crops', 'reminders'])
  const today = todayInSriLanka()
  const address = useCalendarAddress(today)
  const { view, month, day, cropId, costs } = address
  const { from, to } = daysToLoad(view, month, today)
  const timeline = useTimeline(from, to, cropId)
  const cycles = useCropCycles()
  /** The open form with the day it starts with, or what happened to the last one */
  const [form, setForm] = useState<{ day?: string } | 'saved'>()
  const formBox = useRef<HTMLDivElement>(null)

  const failed = timeline.error
  const status = failed instanceof ApiError ? failed.status : undefined
  const noAccess = status === 401 || status === 403
  const thisMonth = month === monthOf(today)
  const now = timeline.dataUpdatedAt
  const crop = cycles.data?.find((cycle) => cycle.id === cropId)
  const adding = typeof form === 'object'

  const showForm = (next: typeof form) => {
    setForm(next)
    // The tapped button goes away; without this a keyboard or screen reader starts at the top again
    formBox.current?.focus()
  }

  const cropName = (cycle: CropCycle) =>
    [
      nameIn(cycle.crop, i18n.language),
      nameIn(cycle.variety, i18n.language),
      cycle.plotName,
      // Two times the same crop on one plot are told apart by the date
      formatReportDate(cycle.plantingDate ?? ''),
    ]
      .filter(Boolean)
      .join(' · ')

  const filters = (
    <div className={styles.filters}>
      <Select
        label={t('filter.crop')}
        value={cropId ?? ''}
        onChange={(event) => address.setCrop(event.target.value)}
        error={cycles.isError && !cycles.data ? t('filter.loadError') : undefined}
      >
        <option value="">{t('filter.allCrops')}</option>
        {cycles.data?.map((cycle) => (
          <option key={cycle.id} value={cycle.id}>
            {cropName(cycle)}
          </option>
        ))}
      </Select>
      <div className={styles.chips}>
        <div role="group" aria-label={t('view.label')} className={styles.chips}>
          <Chip selected={view === 'list'} onClick={() => address.setView('list')}>
            {t('view.list')}
          </Chip>
          <Chip selected={view === 'month'} onClick={() => address.setView('month')}>
            {t('view.month')}
          </Chip>
        </div>
        <Chip selected={costs} onClick={() => address.setCosts(!costs)}>
          {t('filter.costs')}
        </Chip>
      </div>
    </div>
  )

  /** The two dates of the chosen crop's plan; a tap goes there */
  const cropDates = () => {
    if (!crop?.plantingDate || !crop.expectedHarvestDate) return null
    const dates = [{ label: t('crops:cycle.plantingDate'), date: crop.plantingDate }]
    // A finished crop has no plans any more
    if (crop.status === 'ACTIVE' || crop.expectedHarvestDate < today) {
      dates.push({ label: t('crops:card.planned'), date: crop.expectedHarvestDate })
    }
    return (
      <div className={styles.chips}>
        {dates.map(({ label, date }) => (
          <Button key={label} variant="secondary" onClick={() => address.setDay(date)}>
            {label}: {formatReportDate(date)}
          </Button>
        ))}
      </div>
    )
  }

  const pager = (
    <div className={styles.pager}>
      <Button
        variant="secondary"
        aria-label={t('pager.previous')}
        disabled={month <= FIRST_MONTH}
        onClick={() => address.setMonth(addMonths(month, -1))}
      >
        ‹
      </Button>
      <h2 className={styles.month} aria-live="polite">
        {formatMonth(month)}
      </h2>
      <Button
        variant="secondary"
        aria-label={t('pager.next')}
        disabled={month >= LAST_MONTH}
        onClick={() => address.setMonth(addMonths(month, 1))}
      >
        ›
      </Button>
      <Button variant="secondary" onClick={address.showToday}>
        {t('pager.today')}
      </Button>
    </div>
  )

  /** Only days from today on can get a reminder */
  const canAdd = view === 'list' || day >= today
  const addReminder = (
    <div ref={formBox} tabIndex={-1} className={styles.form}>
      {form === 'saved' && <Alert tone="success">{t('add.saved')}</Alert>}
      {adding ? (
        <ReminderEditor
          start={{
            day: form.day,
            place: crop?.status === 'ACTIVE' ? `crop:${String(crop.id)}` : undefined,
          }}
          onDone={() => showForm(undefined)}
          onSaved={() => showForm('saved')}
        />
      ) : (
        canAdd && (
          <Button withIcon onClick={() => showForm({ day: view === 'month' ? day : undefined })}>
            {view === 'month' ? t('add.onDay', { date: formatReportDate(day) }) : t('add.any')}
          </Button>
        )
      )}
    </div>
  )

  const entries = (all: Timeline['items']) =>
    (all ?? []).filter((item) => costs || item.kind !== 'EXPENSE')

  const lists = (data: Timeline) => {
    const items = entries(data.items)
    if (view === 'month') {
      return (
        <TimelineList
          title={formatReportDate(day)}
          items={items.filter((item) => item.date === day)}
          now={now}
          empty={t('list.emptyDay')}
        />
      )
    }
    if (!thisMonth) {
      return (
        <TimelineList
          title={t('list.month')}
          items={items}
          now={now}
          empty={t('list.emptyMonth')}
        />
      )
    }
    const late = data.late ?? []
    const lateKeys = new Set(late.map(keyOf))
    const others = items.filter((item) => !lateKeys.has(keyOf(item)))
    const on = (fits: (date: string) => boolean) => others.filter((item) => fits(item.date ?? ''))
    return (
      <>
        <TimelineList title={t('list.late')} items={late} now={now} />
        <TimelineList
          title={t('list.today')}
          items={on((date) => date === today)}
          now={now}
          empty={t('list.emptyDay')}
        />
        <TimelineList
          title={t('list.coming', { date: formatReportDate(to) })}
          items={on((date) => date > today)}
          now={now}
          empty={t('list.emptyComing')}
        />
        <TimelineList title={t('list.earlier')} items={on((date) => date < today)} now={now} />
      </>
    )
  }

  /** Why there is nothing to show, with the next step */
  const problem = () => {
    if (status === 404) {
      return (
        <Alert tone="error" title={t('page.noCropTitle')}>
          <Button variant="secondary" onClick={() => address.setCrop('')}>
            {t('page.showAll')}
          </Button>
        </Alert>
      )
    }
    return (
      <Alert tone="error" title={t('page.loadErrorTitle')}>
        <p>{t('page.loadErrorText')}</p>
        <Button
          variant="secondary"
          onClick={() => void Promise.all([timeline.refetch(), cycles.refetch()])}
        >
          {t('page.retry')}
        </Button>
      </Alert>
    )
  }

  const calendar = () => {
    const data = timeline.data
    const lateCount = data?.late?.length ?? 0
    return (
      <>
        {filters}
        {cropDates()}
        {pager}
        {/* When only a reload fails, the entries stay, but the farmer knows they may be old */}
        {data && failed && <Alert tone="error">{t('page.reloadError')}</Alert>}
        {lateCount > 0 && !(view === 'list' && thisMonth) && (
          <Alert>
            <p>{t('list.lateElsewhere', { total: lateCount })}</p>
            <Button variant="secondary" onClick={address.showLate}>
              {t('list.showLate')}
            </Button>
          </Alert>
        )}
        {view === 'month' && (
          <MonthGrid
            month={month}
            items={entries(data?.items)}
            now={now}
            today={today}
            selected={day}
            onSelect={address.setDay}
          />
        )}
        {addReminder}
        {data && lists(data)}
        {!data && failed && problem()}
        {!data && !failed && <p role="status">{t('page.loading')}</p>}
      </>
    )
  }

  return (
    <div className={styles.page}>
      <Link to="/farm/crops" className={styles.link}>
        {t('page.back')}
      </Link>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      {noAccess ? (
        <Alert tone="error" title={t('page.noAccessTitle')}>
          {t('page.noAccessText')}
        </Alert>
      ) : (
        calendar()
      )}
    </div>
  )
}
