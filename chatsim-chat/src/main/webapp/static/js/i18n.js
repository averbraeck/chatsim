// All UI texts. Add another language by copying the "en" block; chat.locale in the config picks it.
const dict = {
  en: {
    search: 'Search or start a new chat', newChat: 'New chat', settings: 'Settings', typeMessage: 'Type a message',
    attach: 'Attach a photo', send: 'Send', today: 'Today', yesterday: 'Yesterday', unreadMessages: '{n} unread messages',
    you: 'You', photo: 'Photo', connecting: 'Connecting…', retryHint: 'Not sent. Tap to retry.',
    name: 'Name', about: 'About', save: 'Save', saved: 'Saved', changePassword: 'Change password',
    currentPassword: 'Current password', newPassword: 'New password', repeatPassword: 'Repeat new password',
    passwordMismatch: 'The passwords do not match', passwordChanged: 'Password changed', logout: 'Log out',
    noChats: 'No chats yet. Tap the chat icon to start one.', noResults: 'No results', noMessages: 'No messages yet. Say hi!',
    selectChat: 'Select a chat to start messaging', cancel: 'Cancel', addCaption: 'Add a caption',
    noContacts: 'No contacts found', imageOnly: 'Only images can be sent', session: 'Session', back: 'Back',
    scrollDown: 'Scroll to latest message', profile: 'Profile',
  },
  nl: {
    search: 'Zoek of start een nieuwe chat', newChat: 'Nieuwe chat', settings: 'Instellingen', typeMessage: 'Typ een bericht',
    attach: 'Foto bijvoegen', send: 'Verzenden', today: 'Vandaag', yesterday: 'Gisteren', unreadMessages: '{n} ongelezen berichten',
    you: 'Jij', photo: 'Foto', connecting: 'Verbinden…', retryHint: 'Niet verzonden. Tik om opnieuw te proberen.',
    name: 'Naam', about: 'Info', save: 'Opslaan', saved: 'Opgeslagen', changePassword: 'Wachtwoord wijzigen',
    currentPassword: 'Huidig wachtwoord', newPassword: 'Nieuw wachtwoord', repeatPassword: 'Herhaal nieuw wachtwoord',
    passwordMismatch: 'De wachtwoorden komen niet overeen', passwordChanged: 'Wachtwoord gewijzigd', logout: 'Uitloggen',
    noChats: 'Nog geen chats. Tik op het chat-icoon om er een te starten.', noResults: 'Geen resultaten', noMessages: 'Nog geen berichten. Zeg hallo!',
    selectChat: 'Selecteer een chat om te beginnen', cancel: 'Annuleren', addCaption: 'Bijschrift toevoegen',
    noContacts: 'Geen contacten gevonden', imageOnly: 'Alleen afbeeldingen kunnen worden verstuurd', session: 'Sessie', back: 'Terug',
    scrollDown: 'Naar het laatste bericht', profile: 'Profiel',
  },
};

let lang = 'en';

export function setLocale(locale) {
  const short = String(locale || 'en').slice(0, 2);
  lang = dict[short] ? short : 'en';
}

export function t(key, vars) {
  let s = (dict[lang] && dict[lang][key]) || dict.en[key] || key;
  if (vars) for (const k of Object.keys(vars)) s = s.replace('{' + k + '}', vars[k]);
  return s;
}
