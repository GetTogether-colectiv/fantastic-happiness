const GENERIC_LABEL = 'Buy tickets';

const PLATFORM_NAMES: Record<string, string> = {
  'livetickets.ro': 'LiveTickets',
  'eventim.ro': 'Eventim',
  'eventim.de': 'Eventim',
  'iabilet.ro': 'iaBilet',
};

/** Names the ticket platform when the link leads to a known one, on any of its subdomains. */
export function ticketLabel(ticketUrl: string): string {
  if (!URL.canParse(ticketUrl)) {
    return GENERIC_LABEL;
  }
  const { hostname } = new URL(ticketUrl);
  const domain = Object.keys(PLATFORM_NAMES).find(
    (known) => hostname === known || hostname.endsWith(`.${known}`),
  );
  return domain ? `${GENERIC_LABEL} on ${PLATFORM_NAMES[domain]}` : GENERIC_LABEL;
}
