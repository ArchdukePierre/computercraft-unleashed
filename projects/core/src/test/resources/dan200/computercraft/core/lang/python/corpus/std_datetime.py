from datetime import date, datetime, time, timedelta, timezone
import datetime as dt

d = date(2024, 2, 29)
print(d, repr(d), d.year, d.month, d.day, d.weekday(), d.isoweekday(), d.isocalendar(), d.toordinal(), d.ctime())
print(d + timedelta(days=1), d - timedelta(weeks=1), date(2024, 12, 25) - d, d.replace(year=2023, day=28), d.strftime("%A %d %B %Y, day %j"))
print(date.fromisoformat("2000-01-01"), date.fromordinal(738000), d > date(2024, 1, 1), sorted([date(2020, 5, 1), date(2019, 1, 1)]))
print(f"{d:%d/%m/%y}", format(d, ""), date.min, date.max, hash(d) == hash(date(2024, 2, 29)))
td = timedelta(days=1, hours=2, minutes=3, seconds=4.5)
print(td, repr(td), td.total_seconds(), td.days, td.seconds, td.microseconds, -td, abs(-td), td * 2, td / 2, td // 3)
print(timedelta(0), timedelta(microseconds=1), timedelta(hours=-1), timedelta(days=-1, seconds=1), repr(timedelta(hours=25)))
print(timedelta(minutes=90) / timedelta(minutes=30), timedelta(minutes=100) % timedelta(minutes=30), divmod(timedelta(hours=5), timedelta(hours=2)))
print(timedelta(seconds=1) < timedelta(seconds=2), timedelta(weeks=1) == timedelta(days=7), bool(timedelta()), timedelta.max, timedelta.min)
t = time(13, 45, 30, 250)
print(t, repr(t), t.isoformat("milliseconds"), t.strftime("%I:%M %p"), time(), time(9), time.fromisoformat("07:08:09.500"))
dtm = datetime(2024, 3, 10, 14, 30)
print(dtm, repr(dtm), dtm.date(), dtm.time(), dtm.isoformat(), dtm.isoformat(" ", "minutes"))
print(dtm + timedelta(hours=12), dtm - datetime(2024, 1, 1), datetime.combine(d, t), datetime.fromisoformat("2023-06-01T12:00:05"))
print(datetime.fromtimestamp(0, timezone.utc), datetime.utcfromtimestamp(86400 * 365), datetime(2020, 1, 1).strftime("%Y-%m-%d %H:%M:%S %a"))
print(datetime.strptime("2021-07-04 09:15", "%Y-%m-%d %H:%M"), datetime.strptime("5 Mar 2022", "%d %b %Y"), datetime.strptime("23/11/99 11pm", "%d/%m/%y %I%p"))
utc = timezone.utc
aware = datetime(2024, 1, 1, 12, tzinfo=utc)
est = timezone(timedelta(hours=-5), "EST")
print(aware, repr(aware), aware.utcoffset(), aware.tzname(), aware.astimezone(est), est, repr(est), timezone(timedelta(hours=5, minutes=30)))
print(aware.timestamp(), aware == datetime(2024, 1, 1, 7, tzinfo=est), dt.MINYEAR, dt.MAXYEAR, datetime.min, datetime.max)
for bad in [lambda: date(2023, 2, 29), lambda: date(2024, 13, 1), lambda: time(24), lambda: datetime(2024, 1, 1) - date(2024, 1, 1),
            lambda: datetime.strptime("2024", "%d"), lambda: datetime(2024, 1, 1) < datetime(2024, 1, 1, tzinfo=utc)]:
    try:
        print(bad())
    except (ValueError, TypeError) as e:
        print(type(e).__name__, e)
print(type(datetime.now()).__name__, isinstance(datetime.now(), date), date.today() <= date.today())
