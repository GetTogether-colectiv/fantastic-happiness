import { ticketLabel } from './ticket-label';

describe('ticketLabel', () => {
  it.each([
    ['https://www.livetickets.ro/bilete/concert', 'Buy tickets on LiveTickets'],
    ['https://www.eventim.ro/event/7', 'Buy tickets on Eventim'],
    ['https://www.eventim.de/event/7', 'Buy tickets on Eventim'],
    ['https://m.iabilet.ro/bilete-concert', 'Buy tickets on iaBilet'],
    ['HTTPS://IABILET.RO', 'Buy tickets on iaBilet'],
  ])('names the platform of %s', (url, label) => {
    expect(ticketLabel(url)).toBe(label);
  });

  it.each([
    'https://example.com/tickets',
    'https://eventim.ro.example.com',
    'https://noteventim.ro',
    'https://example.com/?from=eventim.ro',
    'not a link',
  ])('stays generic for %s', (url) => {
    expect(ticketLabel(url)).toBe('Buy tickets');
  });
});
