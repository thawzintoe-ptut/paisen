# PaiSeN privacy policy

Last updated: 29 December 2026

PaiSeN is an expense tracker made by Thaw Zin Toe. This policy explains what the app does with
your data. The short version: your own spending stays on your phone. Shared groups use the
internet after you sign in to share, and the app checks with Google which of its features are on,
sending nothing about your spending. There are two exceptions you choose, both on Android. Saying an
expense in a language your phone cannot recognise offline, or letting PaiSeN listen in all its
languages at once, sends your voice to Google to turn it into text. Asking Gemini to add, change or delete an expense tells Gemini what you said.
The released app does not work with Gemini yet, and does not have the Say expense widget, quick settings tile or
talking panel. This policy already covers them.

## What stays on your phone

These are stored in the app's private storage and are never sent anywhere:

- your transactions, categories, sub-categories, notes and shop rules
- the bank slips the app reads, and the text it reads from them
- a copy of a picture you share with PaiSeN, or pick in it, that it cannot read, so you can type the
  amount in. The app removes it when you do, when you say it is not yours, or after 7 days. You can
  change the 7 days in Settings, under **Unread slip pictures**.
- for a goal jar, the last 4 digits of your own accounts that your slips moved money to, so the app
  can tell a move to savings from spending. It keeps no full account number.
- which bank slip paid a friend back, or came from a friend who paid you back, in a shared group, and
  the name the slip printed for them, so the app knows that slip and that name the next time
- your reports and settings
- an expense you asked Gemini to add, until you open PaiSeN to check it
- a change or a delete you asked Gemini for, until you open PaiSeN. After 10 minutes PaiSeN no longer
  shows it, and removes it the next time you open the app.

On iPhone, if you ask Siri or a Shortcut for your spending, the app gives the total to Siri or
that Shortcut on your phone, after the phone is unlocked. With **App lock** on, it gives no total,
and its notifications show no amounts, shop names or people's names.

On Android 16 and later, PaiSeN can take an expense from Google's Gemini app, if Gemini offers PaiSeN
to you and you ask it to. Gemini hears what you say, under Google's privacy policy, and gives PaiSeN
the amount and any words, day, currency or group you said. PaiSeN answers that the expense is saved,
with its amount, category and day, or that it is not saved yet. Gemini cannot change or delete an
expense: PaiSeN opens it, and you tap Save or Delete. PaiSeN's answer to Gemini is then the same whether
or not it found the expense. It never gives Gemini a total, another expense or anything from a slip.

The app has no ads. It does not sell or share your data.

**Usage counts.** To learn whether the app works for people, it sends PostHog, an analytics service
with servers in the EU, counts of what happens in the app:
that a slip was filed or checked (and whether you changed what was read, and whether it was a new kind
of slip, never which bank), that you added an expense by hand, put money in your goal jar, made a
group or joined one by invite, asked someone to pay (with a card or in words), or recorded a payment
(typed in or from a slip), that you opened Today (once a day), that the app started, and that it crashed. It also counts which screen you
opened, which first-run step you reached and whether you allowed photos, what an import found or
why it stopped, how many slips wait in To check, that you forgot a shop or moved a slip from a
common shop, that a notification was shown or tapped, what you did with a card on Today, and which
notification or app lock switch you turned on or off. In the Android talking panel it counts what
went wrong: that nothing was heard or understood, that the microphone or the voice service did not
work, or that you corrected, undid or left an expense. It never counts what you said.

Each count holds only its name, a yes or no, a word from a fixed list (such as a screen's name), and
numbers only as ranges such as "2-5". With it go the app's version, Android or iOS, the app's
language, how long ago you finished first run (as a range such as "8-30 days"), and a random number
made for this install. It never holds an amount, a shop name, a slip reference, a person's name,
your account, your email or your phone's name. The app asks PostHog not to work out where
you are from the request, and to keep no profile for the install. Turn it off in **Settings › Share
usage counts**; nothing more is sent after that.

If the app crashes, it writes a short report that stays on your phone unless you choose Share. Only
the fact that it crashed is counted.

The app also turns off Android cloud backup, Android phone-to-phone transfer and iCloud backup for
its ledger. To move your ledger to a new phone, use **Settings › Export** and **Import**. The export
file goes only where you choose to put it. It is locked with a password you choose, unless you pick
**Save without a password**; a file saved that way can be read by anyone who gets it. PaiSeN never
stores the password, so it cannot open a locked file for you if you forget it. If your ledger ever
fails to open, the app can share that file too, for someone who helps you. It always has a password.
If you start fresh after that, the old ledger stays on this phone until you delete it in
**Settings › Safety and privacy › Old ledger**.
On iPhone, the account name the app learns from your own slips stays out of backups too. The app's
other settings are still part of an iCloud or computer backup of the phone if you have one turned on.

When you ask someone to pay with a "Pay me" card, it goes only where you send it from your phone's
share sheet. The picture shows the group's name, the person's name and the amount. Its QR holds your
full PromptPay ID, which can be your phone number or your national ID number. The message sent with it
can also hold the group's invite link, which lets people join the group. Anyone who gets the card,
or has it forwarded to them, gets all of this.

If you save a "Pay me" picture, it goes to your phone's Pictures folder, where your other apps with
photo access can see it.

## Permissions

| Permission | Why the app asks |
|---|---|
| Photos | To read payment slips from the folders or album you choose. Slips are read on the phone. Picking one slip picture yourself does not need this permission. |
| Microphone and speech recognition | To turn what you say into an expense, in Quick add or in the Android panel that the Say expense widget and quick settings tile open. The panel listens only after you tap one of them, shows what it heard, and stops when you close it, leave it or stay quiet. It reads its answers aloud, amounts included, with a voice already on your phone, and stays silent when the phone is on silent or vibrate. With App lock on, the widget and tile open the app instead. On iPhone, recognition runs on the phone and nothing is recorded or uploaded. On Android, a language with an offline pack is recognised on the phone. A language without one, such as Burmese, goes to the phone's speech service, usually Google, which sends your voice to its servers and returns the words. PaiSeN says so before you speak, and keeps no audio. On Android 13 and later, PaiSeN also gives the speech service a list of words to expect, such as "coffee" and "baht". The names of your own categories are on that list only when the language is recognised on the phone. The Android panel can listen in English, Burmese and Thai at once: it records one sentence of up to 10 seconds in memory, or up to 20 seconds while you hold the microphone button, gives it to the phone's speech service in each language, and drops it. Every sentence then goes to that service online when one of the three has no offline pack, English too. PaiSeN asks you once before it does this, and if you say no it listens in one language. Choose one language at the top of the panel to stop it later: PaiSeN keeps that choice until you choose All again. If you tap Download for a voice language, Android fetches it from Google. |
| Notifications | To tell you when someone changes a shared group, and the day before a repeating shared expense adds itself. |
| Internet | For shared groups, and to check which app features are on (see Feature switches). Online voice is sent by Android's speech service, not by PaiSeN. |

On Android, the slip reader is Google's ML Kit with its model built into the app. The app removes
ML Kit's usage-statistics uploader, so ML Kit sends nothing to Google.

## Feature switches

Some features can be turned on or off without a new version of the app, for example the support for
other currencies. To know which are on, the app asks Google Firebase Remote Config at most twice a
day, after it has opened. It sends:

- the app's version and the language you use it in
- the app's Firebase installation ID and its sign-in token, which Firebase makes for this install of
  PaiSeN; they are not tied to your name, your Google account or your spending

To make that installation ID, the app starts Google Firebase on the phone the first time it checks,
even if you never sign in.

It sends nothing about your transactions, slips, reports, categories or groups. The answer is a short
list of features and whether each is on. If the check fails or you are offline, the app uses the
answer it last saved, and otherwise its own defaults.

## Shared groups

Shared groups are optional. If you never sign in, nothing about your spending or your groups leaves
your phone; only the feature check below is sent.

When you sign in to share, the app uses **Sign in with Google**, or **Sign in with Apple** on
iPhone, through Google Firebase Authentication. Firebase keeps the name and email address that
account gives it so it can recognise you next time.

For each shared group, these are stored with Google Firebase (Cloud Firestore) in Singapore:

- the group's name and the members' names
- the shared expenses and payments, and who added each one
- a PromptPay ID, if you add one
- a push token for each phone, so it can be told when someone changes the group
- which phone your account is signed in on (one phone at a time)
- with Play on: the day a trip was marked ended, the word a member left on a payment (Thanks, Well
  played or Cheers) and who left it, and whether you turned *Stamps and awards* off for groups. A
  word you leave stores the id of the payment it sits on, and goes when you leave the group or
  delete your account.

Your own play (runs, stamps, guesses, challenges, goal jars and month seals) is worked out on your
phone, is kept in your backup file, and is never part of a group.

Every member of a group can see that group's data. Your own spending, slips and reports are not
part of a shared group and never leave your phone.

### Notifications

When you change a shared group, your phone sends a short notice (the group, its title and a line of
text such as who added what) to a small server run on Cloudflare Workers. The server checks that
you are a member, then asks Firebase Cloud Messaging (Google), and Apple's push service for
iPhones, to deliver the notice to the other members' phones. The server does not store the notice.
Cloudflare keeps error logs for a few days.

## How long data is kept

- Data on your phone stays until you delete it or uninstall the app.
- Shared-group data stays while the group exists. When a group's creator deletes it for everyone,
  the group leaves every member's phone, and the server stops giving out its expenses, payments and
  members' names. About 30 days later its data is erased from Firebase. To have it erased sooner, email
  the address below.
- When you **delete your account** in Settings, the app deletes your Firebase account and removes
  you from every group. The expenses and payments you added stay in each group's history, so the
  other members' balances stay correct.
- When you **sign out**, shared groups leave your phone. Your own spending stays.

## Delete your account

**In the app:** Settings → Shared groups account → Delete account. The app may ask you to sign
in once more. It then:
- removes you from every shared group, and frees your name in them
- removes this phone's push registration
- deletes your Firebase account, with its name, email address and user ID
- removes the shared groups from this phone

The expenses and payments you added stay in each group's history, so the other members'
balances stay correct. Those entries, and the record of the invite you joined with, keep your
Firebase user ID, a random code that no longer leads to a name or an email address once the
account is gone. Your own spending on the phone is not touched; uninstalling the app
removes it.

**Without the app:** email developer.ptut@gmail.com from the account you signed in with,
with the subject "Delete my PaiSeN account". Your account and shared-group data are deleted
within 30 days, and you get a reply when it is done.

## Children

PaiSeN is not made for children under 13 and does not knowingly collect their data.

## Changes to this policy

If this policy changes, the new version will be published in this file, with a new date at the
top. You can see every past version in the repository's history.

## Contact

Questions about your data, or a request to delete it: developer.ptut@gmail.com

**Settings › Send feedback** opens a feedback form on Tally (tally.so) in your browser, with the
app version, your phone model and the app language filled in. Nothing is sent unless you submit
the form. Tally keeps what you submit; see its privacy policy at https://tally.so/help/privacy-policy.
If the phone has no browser, the row opens your own email app instead.
