'use strict';

const state = {
  cities: [],
  dates: [],
  movies: [],
  events: [],
  snacks: [],
  offers: [],
  bookings: [],
  baseFeePerSeat: 30,
  gstRate: 0.18,

  city: localStorage.getItem('bms_city') || 'Bengaluru',
  profile: JSON.parse(localStorage.getItem('bms_profile') || 'null'),
  activeTab: 'Movies',
  langFilter: 'All',
  formatFilter: 'All',
  genreFilter: 'All',
  slideIndex: 0,
  carouselTimer: null,

  favTheatres: new Set(JSON.parse(localStorage.getItem('bms_favs') || '[]')),

  // Active booking flow
  view: 'home',
  activeMovie: null,
  selectedLang: null,
  selectedFormat: null,
  selectedDate: null,
  theatreRows: [],
  timeFilter: 'All',
  activeShow: null,
  activeTheatreName: '',
  desiredSeatCount: 2,
  seatTiers: [],
  occupiedSeats: new Set(),
  selectedSeats: new Set(),
  snackQty: {},
  fbCategory: 'All',
  promoCode: '',
  pendingEvent: null,
  activeTicket: null
};

const SLIDES = [
  {
    pill: 'IMAX 3D EXCLUSIVE',
    title: 'Starlight Odyssey',
    desc: 'Experience the biggest sci-fi spectacle of the season in IMAX 3D & Dolby Atmos.',
    cta: 'Book Tickets',
    movieId: 'starlight-odyssey',
    bg: 'linear-gradient(120deg, #101938 0%, #1e3a8a 60%, #f59e0b 140%)'
  },
  {
    pill: 'BANK & PROMO OFFER',
    title: 'Flat ₹150 OFF on Tickets',
    desc: 'Use promo code BMS150 on bookings ₹500+ or FIRST100 on your first booking.',
    cta: 'View Offers',
    action: 'offers',
    bg: 'linear-gradient(120deg, #4b0d20 0%, #b91c3c 60%, #f84464 130%)'
  },
  {
    pill: 'LIVE CONCERTS & STANDUP',
    title: 'Weekend Live Events',
    desc: 'Grab early-bird passes for music festivals, comedy nights, and stadium sports.',
    cta: 'Explore Events',
    tab: 'Events',
    bg: 'linear-gradient(120deg, #18233a 0%, #4c1d95 65%, #ec4899 135%)'
  }
];

function formatINR(n) {
  return '₹' + Math.round(Number(n || 0)).toLocaleString('en-IN');
}

function formatDuration(mins) {
  return `${Math.floor(mins / 60)}h ${mins % 60}m`;
}

function esc(v) {
  return String(v ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function toast(msg, type = 'info') {
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.textContent = msg;
  document.getElementById('toastWrap').appendChild(el);
  setTimeout(() => {
    el.style.opacity = '0';
    el.style.transition = 'opacity 0.25s';
    setTimeout(() => el.remove(), 260);
  }, 3200);
}

async function api(url, options = {}) {
  const res = await fetch(url, options);
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`);
  return data;
}

function showView(name) {
  state.view = name;
  ['viewHome', 'viewMovieDetail', 'viewShowtimes', 'viewSeats', 'viewCheckout', 'viewTicket'].forEach(id => {
    document.getElementById(id).classList.add('hidden');
  });
  const map = {
    home: 'viewHome',
    detail: 'viewMovieDetail',
    showtimes: 'viewShowtimes',
    seats: 'viewSeats',
    checkout: 'viewCheckout',
    ticket: 'viewTicket'
  };
  document.getElementById(map[name]).classList.remove('hidden');
  document.getElementById('siteFooter').classList.toggle('hidden', name === 'seats');
  window.scrollTo(0, 0);
}

function openModal(id) {
  document.getElementById(id).classList.remove('hidden');
  document.body.style.overflow = 'hidden';
}

function closeModal(id) {
  document.getElementById(id).classList.add('hidden');
  const openAny = document.querySelector('.modal-backdrop:not(.hidden), .drawer-backdrop:not(.hidden)');
  if (!openAny) document.body.style.overflow = '';
}

function posterSvg(item, w = 300, h = 450) {
  const a = item.accentColor || '#f84464';
  const b = item.secondaryColor || '#1e293b';
  const id = `p-${item.id}-${w}`;
  const isMini = w <= 200;
  const maxTitleChars = isMini ? 11 : w < 260 ? 14 : 18;
  const rawTitle = String(item.title || '');
  const words = rawTitle.split(' ');
  let line1 = '';
  let line2 = '';
  for (const word of words) {
    if ((line1 + ' ' + word).trim().length <= maxTitleChars) {
      line1 = (line1 + ' ' + word).trim();
    } else if (!line2) {
      line2 = word;
    } else if ((line2 + ' ' + word).length <= maxTitleChars) {
      line2 += ' ' + word;
    } else {
      line2 = line2.slice(0, Math.max(1, maxTitleChars - 1)) + '…';
      break;
    }
  }
  const titleSize = isMini ? 20 : w < 260 ? 22 : 27;
  const tagText = String(item.tagline || item.subtitle || '');
  const clippedTag = tagText.length > (w < 260 ? 24 : 30) ? tagText.slice(0, (w < 260 ? 23 : 29)) + '…' : tagText;
  const titleY = line2 ? h * 0.62 : h * 0.68;
  return `
    <svg viewBox="0 0 ${w} ${h}" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="${esc(item.title)}">
      <defs>
        <linearGradient id="${id}" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stop-color="${b}" />
          <stop offset="100%" stop-color="#0b0e17" />
        </linearGradient>
      </defs>
      <rect width="${w}" height="${h}" fill="url(#${id})" />
      <circle cx="${w * 0.65}" cy="${h * 0.34}" r="${w * 0.34}" fill="${a}" opacity="0.22" />
      <circle cx="${w * 0.65}" cy="${h * 0.34}" r="${w * 0.19}" fill="none" stroke="${a}" stroke-width="4" opacity="0.85" />
      <path d="M0 ${h * 0.72} L${w * 0.45} ${h * 0.42} L${w} ${h * 0.65} L${w} ${h} L0 ${h} Z" fill="${a}" opacity="0.18" />
      <rect x="${w * 0.08}" y="${line2 ? h * 0.50 : h * 0.56}" width="${w * 0.24}" height="4" rx="2" fill="${a}" />
      <text x="${w * 0.08}" y="${titleY}" fill="#fff" font-family="Roboto, sans-serif" font-weight="900" font-size="${titleSize}">${esc(line1)}</text>
      ${line2 ? `<text x="${w * 0.08}" y="${titleY + titleSize + 2}" fill="#fff" font-family="Roboto, sans-serif" font-weight="900" font-size="${titleSize}">${esc(line2)}</text>` : ''}
      ${isMini ? '' : `<text x="${w * 0.08}" y="${line2 ? titleY + titleSize * 2 + 6 : h * 0.75}" fill="rgba(255,255,255,0.72)" font-family="Roboto, sans-serif" font-weight="600" font-size="${w < 260 ? 10.5 : 12}">${esc(clippedTag)}</text>`}
    </svg>
  `;
}

function qrSvg(seed) {
  const size = 21;
  let hash = 7;
  const s = String(seed || 'BMS-00000');
  for (let i = 0; i < s.length; i++) hash = (hash * 37 + s.charCodeAt(i)) & 0x7fffffff;
  let cells = '';
  const drawFinder = (ox, oy) => {
    cells += `<rect x="${ox}" y="${oy}" width="7" height="7" fill="#111"/><rect x="${ox + 1}" y="${oy + 1}" width="5" height="5" fill="#fff"/><rect x="${ox + 2}" y="${oy + 2}" width="3" height="3" fill="#111"/>`;
  };
  drawFinder(0, 0);
  drawFinder(size - 7, 0);
  drawFinder(0, size - 7);
  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      const inFinder = (r < 8 && c < 8) || (r < 8 && c >= size - 8) || (r >= size - 8 && c < 8);
      if (inFinder) continue;
      hash = (hash * 1103515245 + 12345) & 0x7fffffff;
      if ((hash >> 16) % 2 === 0) {
        cells += `<rect x="${c}" y="${r}" width="1" height="1" fill="#111"/>`;
      }
    }
  }
  return `<svg viewBox="0 0 ${size} ${size}" xmlns="http://www.w3.org/2000/svg" shape-rendering="crispEdges"><rect width="${size}" height="${size}" fill="#fff"/>${cells}</svg>`;
}

function vehicleSvg(count) {
  // Iconic BookMyShow seat-count vehicle progression
  const label = count === 1 ? 'Bicycle' : count === 2 ? 'Scooter' : count <= 3 ? 'Auto' : count <= 5 ? 'Sedan' : count <= 7 ? 'SUV' : 'Mini Bus';
  const scale = Math.min(1.25, 0.78 + count * 0.06);
  const bodyW = 46 + count * 11;
  return `
    <div style="text-align:center;">
      <svg viewBox="0 0 180 80" width="165" height="74" aria-label="${label}">
        <rect x="${90 - bodyW / 2}" y="22" width="${bodyW}" height="32" rx="10" fill="#f84464" opacity="0.14" stroke="#f84464" stroke-width="2.5"/>
        <rect x="${96 - bodyW / 2}" y="28" width="${bodyW - 12}" height="14" rx="5" fill="#fff" stroke="#f84464" stroke-width="1.5"/>
        <circle cx="${90 - bodyW / 2 + 16}" cy="58" r="${8 * Math.min(1.1, scale)}" fill="#333545"/>
        <circle cx="${90 + bodyW / 2 - 16}" cy="58" r="${8 * Math.min(1.1, scale)}" fill="#333545"/>
      </svg>
      <div style="font-size:0.72rem;font-weight:700;color:#666c7b;margin-top:2px;">${count} ${count === 1 ? 'Seat' : 'Seats'} &bull; ${label}</div>
    </div>
  `;
}

async function init() {
  try {
    const [catalog, bookings] = await Promise.all([api('/api/catalog'), api('/api/bookings')]);
    state.cities = catalog.cities || [];
    state.dates = catalog.dates || [];
    state.movies = catalog.movies || [];
    state.events = catalog.events || [];
    state.snacks = catalog.snacks || [];
    state.offers = catalog.offers || [];
    state.baseFeePerSeat = catalog.baseFeePerSeat || 30;
    state.gstRate = catalog.gstRate || 0.18;
    state.bookings = bookings || [];
    state.selectedDate = state.dates[0]?.key || null;

    document.getElementById('currentCityLabel').textContent = state.city;
    if (state.profile?.name) {
      document.getElementById('signInBtn').textContent = state.profile.name.split(' ')[0];
    }

    renderCarousel();
    populateFilters();
    renderHomeMovies();
    renderEventsPreview();
    updateBookingBadge();
    bindEvents();
  } catch (err) {
    toast('Failed to load catalog from Java server: ' + err.message);
  }
}

function renderCarousel() {
  const track = document.getElementById('carouselTrack');
  const dots = document.getElementById('carouselDots');
  track.innerHTML = SLIDES.map((s, idx) => {
    const m = s.movieId ? state.movies.find(x => x.id === s.movieId) : state.movies[idx % state.movies.length];
    return `
      <div class="carousel-slide" style="background:${s.bg};">
        <div class="slide-copy">
          <span class="slide-pill">${esc(s.pill)}</span>
          <h2>${esc(s.title)}</h2>
          <p>${esc(s.desc)}</p>
          <button type="button" class="btn-bms-white" data-slide-action="${idx}">${esc(s.cta)}</button>
        </div>
        <div class="slide-graphic">${m ? posterSvg(m, 320, 220) : ''}</div>
      </div>
    `;
  }).join('');

  dots.innerHTML = SLIDES.map((_, i) => `<button type="button" class="carousel-dot ${i === state.slideIndex ? 'active' : ''}" data-dot="${i}" aria-label="Slide ${i + 1}"></button>`).join('');
  updateCarousel();
  if (state.carouselTimer) clearInterval(state.carouselTimer);
  state.carouselTimer = setInterval(() => {
    state.slideIndex = (state.slideIndex + 1) % SLIDES.length;
    updateCarousel();
  }, 5500);
}

function updateCarousel() {
  document.getElementById('carouselTrack').style.transform = `translateX(-${state.slideIndex * 100}%)`;
  document.querySelectorAll('.carousel-dot').forEach((d, i) => d.classList.toggle('active', i === state.slideIndex));
}

function populateFilters() {
  const langs = [...new Set(state.movies.flatMap(m => m.languages))];
  const formats = [...new Set(state.movies.flatMap(m => m.formats))];
  const genres = [...new Set(state.movies.flatMap(m => m.genres))];
  document.getElementById('langFilter').innerHTML = `<option value="All">All Languages</option>` + langs.map(l => `<option value="${esc(l)}">${esc(l)}</option>`).join('');
  document.getElementById('formatFilter').innerHTML = `<option value="All">All Formats</option>` + formats.map(f => `<option value="${esc(f)}">${esc(f)}</option>`).join('');
  document.getElementById('genreFilter').innerHTML = `<option value="All">All Genres</option>` + genres.map(g => `<option value="${esc(g)}">${esc(g)}</option>`).join('');
}

function movieCardHtml(m, showPremiereTag = false) {
  return `
    <article class="poster-card" data-open-movie="${esc(m.id)}">
      <div class="poster-card-art">
        ${posterSvg(m, 300, 450)}
        ${showPremiereTag ? '<span class="poster-tag-top">PREMIERE</span>' : ''}
        <div class="poster-rating-bar">
          <span class="star">&#9733;</span>
          <span>${m.rating.toFixed(1)}/10</span>
          <span class="votes">${esc(m.votes)}</span>
        </div>
      </div>
      <h3>${esc(m.title)}</h3>
      <p class="p-genres">${esc(m.genres.join('/'))}</p>
      <p class="p-formats">${esc(m.languages.slice(0, 2).join(', '))} &bull; ${esc(m.formats.join(', '))}</p>
    </article>
  `;
}

function renderHomeMovies() {
  const filtered = state.movies.filter(m => {
    const okL = state.langFilter === 'All' || m.languages.includes(state.langFilter);
    const okF = state.formatFilter === 'All' || m.formats.includes(state.formatFilter);
    const okG = state.genreFilter === 'All' || m.genres.includes(state.genreFilter);
    return okL && okF && okG;
  });

  const rec = filtered.filter(m => m.recommended);
  const display = rec.length ? rec : filtered;
  document.getElementById('recommendedGrid').innerHTML = display.length
    ? display.map(m => movieCardHtml(m, false)).join('')
    : '<p style="color:#666c7b;">No movies match the selected filters.</p>';

  const prem = state.movies.filter(m => m.premiere);
  document.getElementById('premiereGrid').innerHTML = prem.map(m => movieCardHtml(m, true)).join('');
}

function eventCardHtml(e) {
  return `
    <article class="event-card" data-open-event="${esc(e.id)}">
      <div class="event-art">
        ${posterSvg(e, 400, 250)}
        <div class="event-date-strip">${esc(e.dateLabel)} &bull; ${esc(e.time)}</div>
      </div>
      <div class="event-body">
        <h3>${esc(e.title)}</h3>
        <p class="ev-venue">${esc(e.venue)}</p>
        <p class="ev-meta">${esc(e.subtitle)}</p>
        <div class="event-price">${formatINR(e.price)} onwards</div>
      </div>
    </article>
  `;
}

function renderEventsPreview() {
  document.getElementById('eventsPreviewGrid').innerHTML = state.events.slice(0, 4).map(eventCardHtml).join('');
}

function switchTab(tab) {
  state.activeTab = tab;
  document.querySelectorAll('.sub-link').forEach(b => b.classList.toggle('active', b.dataset.tab === tab));
  showView('home');
  const moviesView = document.getElementById('homeMoviesView');
  const catView = document.getElementById('categoryCatalogView');
  if (tab === 'Movies') {
    moviesView.classList.remove('hidden');
    catView.classList.add('hidden');
  } else {
    moviesView.classList.add('hidden');
    catView.classList.remove('hidden');
    const items = state.events.filter(e => e.category === tab);
    document.getElementById('categoryHeading').textContent = `${tab} in ${state.city}`;
    document.getElementById('categorySub').textContent = `${items.length} curated experiences available to book now`;
    document.getElementById('categoryGrid').innerHTML = items.map(eventCardHtml).join('');
  }
}

/* View 2: Movie Detail */
function openMovieDetail(movieId) {
  const m = state.movies.find(x => x.id === movieId);
  if (!m) return;
  state.activeMovie = m;
  state.selectedLang = m.languages[0];
  state.selectedFormat = m.formats[0];

  const el = document.getElementById('viewMovieDetail');
  el.innerHTML = `
    <div class="detail-hero">
      <div class="detail-bg-glow" style="background:radial-gradient(circle at 75% 30%, ${m.accentColor}66, ${m.secondaryColor}88 55%, #1a1a1a 85%);"></div>
      <div class="container detail-inner">
        <div class="detail-poster">${posterSvg(m, 300, 450)}</div>
        <div class="detail-info">
          <button type="button" class="detail-back" data-go="home">&larr; Back to Movies</button>
          <h1>${esc(m.title)}</h1>
          <div class="rating-box">
            <span class="big-star">&#9733;</span>
            <strong>${m.rating.toFixed(1)}/10</strong>
            <span>(${esc(m.votes)})</span>
          </div>
          <div class="pill-tags">
            <span class="tag-light">${esc(m.formats.join(', '))}</span>
            <span class="tag-light">${esc(m.languages.join(', '))}</span>
          </div>
          <p class="detail-meta-line">${formatDuration(m.durationMinutes)} &bull; ${esc(m.genres.join(', '))} &bull; ${esc(m.certificate)} &bull; ${esc(m.releaseDate)}</p>
          <button type="button" class="btn-bms detail-cta" data-start-book="${esc(m.id)}">Book tickets</button>
        </div>
      </div>
    </div>

    <div class="detail-content">
      <div class="container">
        <div class="detail-block">
          <h2>About the movie</h2>
          <p>${esc(m.synopsis)}</p>
        </div>
        <div class="detail-block">
          <h2>Cast</h2>
          <div class="people-row">
            ${m.cast.map(p => `
              <div class="person-card">
                <div class="person-avatar" style="background:${p.color};">${esc(p.name.split(' ').map(w => w[0]).slice(0, 2).join(''))}</div>
                <strong>${esc(p.name)}</strong>
                <span>as ${esc(p.role)}</span>
              </div>
            `).join('')}
          </div>
        </div>
        <div class="detail-block">
          <h2>Crew</h2>
          <div class="people-row">
            ${m.crew.map(p => `
              <div class="person-card">
                <div class="person-avatar" style="background:${p.color};">${esc(p.name.split(' ').map(w => w[0]).slice(0, 2).join(''))}</div>
                <strong>${esc(p.name)}</strong>
                <span>${esc(p.role)}</span>
              </div>
            `).join('')}
          </div>
        </div>
      </div>
    </div>
  `;
  showView('detail');
}

function openFormatSelector(movie) {
  document.getElementById('formatModalMovie').textContent = movie.title;
  document.getElementById('formatModalBody').innerHTML = movie.languages.map(lang => `
    <div class="format-group">
      <div class="format-lang-title">${esc(lang)}</div>
      <div class="format-chips">
        ${movie.formats.map(fmt => `<button type="button" class="format-chip" data-pick-lf="${esc(lang)}|${esc(fmt)}">${esc(fmt)}</button>`).join('')}
      </div>
    </div>
  `).join('');
  openModal('formatModal');
}

/* View 3: Theatre & Showtimes Matrix */
async function openShowtimesView() {
  const m = state.activeMovie;
  if (!m) return;
  try {
    const data = await api(`/api/movies/${encodeURIComponent(m.id)}/showtimes?city=${encodeURIComponent(state.city)}&date=${encodeURIComponent(state.selectedDate)}`);
    state.theatreRows = data.theatres || [];
    renderShowtimesView();
    showView('showtimes');
  } catch (err) {
    toast('Could not fetch showtimes: ' + err.message);
  }
}

function slotHour(timeStr) {
  const [hm, ampm] = timeStr.split(' ');
  let h = parseInt(hm.split(':')[0], 10);
  if (ampm === 'PM' && h !== 12) h += 12;
  if (ampm === 'AM' && h === 12) h = 0;
  return h;
}

function slotMinutes(timeStr) {
  const [hm, ampm] = timeStr.split(' ');
  let [h, m] = hm.split(':').map(n => parseInt(n, 10));
  if (ampm === 'PM' && h !== 12) h += 12;
  if (ampm === 'AM' && h === 12) h = 0;
  return h * 60 + m;
}

function renderShowtimesView() {
  const m = state.activeMovie;
  const el = document.getElementById('viewShowtimes');

  const rowsHtml = state.theatreRows.map(t => {
    const filteredShows = t.shows
      .filter(s => {
        if (state.timeFilter === 'All') return true;
        const h = slotHour(s.time);
        if (state.timeFilter === 'Morning') return h < 12;
        if (state.timeFilter === 'Afternoon') return h >= 12 && h < 16;
        if (state.timeFilter === 'Evening') return h >= 16 && h < 20;
        return h >= 20;
      })
      .slice()
      .sort((a, b) => slotMinutes(a.time) - slotMinutes(b.time));
    if (!filteredShows.length) return '';
    const fav = state.favTheatres.has(t.id);
    return `
      <div class="theatre-row">
        <div class="theatre-info">
          <button type="button" class="fav-btn ${fav ? 'active' : ''}" data-fav="${esc(t.id)}" title="Favourite Theatre">${fav ? '&#9829;' : '&#9825;'}</button>
          <div>
            <h3>${esc(t.name)}</h3>
            <div class="theatre-amenities">
              <span class="am-mticket">&#128241; M-Ticket</span>
              <span class="am-fb">&#127871; Food &amp; Beverage</span>
            </div>
          </div>
        </div>
        <div class="theatre-shows">
          ${filteredShows.map(s => `
            <button type="button" class="slot-pill ${esc(s.status)}" data-pick-show="${esc(s.showId)}" data-theatre-name="${esc(t.name)}" title="${s.availableCount} seats left • Classic ₹180 | Prime ₹280 | Recliner ₹490">
              <strong>${esc(s.time)}</strong>
              <span>${esc(s.format)}</span>
            </button>
          `).join('')}
          <div class="cancel-note">${t.cancellable ? '&#9679; Cancellation available' : '&#9679; Non-cancellable'}</div>
        </div>
      </div>
    `;
  }).join('');

  el.innerHTML = `
    <div class="showtime-header">
      <div class="container">
        <button type="button" class="detail-back" data-open-movie="${esc(m.id)}">&larr; Back to Movie</button>
        <h1>${esc(m.title)} (${esc(state.selectedLang || m.languages[0])})</h1>
        <div class="showtime-header-meta">
          <span class="cert-circle">${esc(m.certificate)}</span>
          ${m.genres.map(g => `<span class="genre-outline">${esc(g)}</span>`).join('')}
          <span style="margin-left:8px;color:#cbd2e6;">${esc(state.selectedFormat || m.formats[0])} &bull; ${esc(state.city)}</span>
        </div>
      </div>
    </div>

    <div class="showtime-controls-bar">
      <div class="container showtime-controls-inner">
        <div class="date-strip">
          ${state.dates.map(d => `
            <button type="button" class="date-pill ${state.selectedDate === d.key ? 'active' : ''}" data-pick-date="${esc(d.key)}">
              <span>${esc(d.dow)}</span>
              <strong>${esc(d.day)}</strong>
              <span>${esc(d.month)}</span>
            </button>
          `).join('')}
        </div>
        <div class="inline-filters">
          <select id="timeFilterSelect" class="bms-select" aria-label="Filter showtime">
            <option value="All" ${state.timeFilter === 'All' ? 'selected' : ''}>All Show Timings</option>
            <option value="Morning" ${state.timeFilter === 'Morning' ? 'selected' : ''}>Morning (Before 12 PM)</option>
            <option value="Afternoon" ${state.timeFilter === 'Afternoon' ? 'selected' : ''}>Afternoon (12 - 4 PM)</option>
            <option value="Evening" ${state.timeFilter === 'Evening' ? 'selected' : ''}>Evening (4 - 8 PM)</option>
            <option value="Night" ${state.timeFilter === 'Night' ? 'selected' : ''}>Night (After 8 PM)</option>
          </select>
        </div>
      </div>
    </div>

    <div class="matrix-legend-wrap">
      <div class="container">
        <div class="matrix-card">
          <div class="matrix-legend">
            <span><i class="dot green"></i>Available</span>
            <span><i class="dot amber"></i>Fast Filling</span>
            <span><i class="dot red"></i>Almost Full</span>
          </div>
          ${rowsHtml || '<p style="padding:2rem;text-align:center;color:#666c7b;">No shows match this time filter. Try choosing All Show Timings.</p>'}
        </div>
      </div>
    </div>
  `;

  document.getElementById('timeFilterSelect')?.addEventListener('change', e => {
    state.timeFilter = e.target.value;
    renderShowtimesView();
  });
}

/* Signature "How Many Seats?" Modal */
function openSeatCountModal() {
  document.getElementById('vehicleArt').innerHTML = vehicleSvg(state.desiredSeatCount);
  document.getElementById('seatCountPills').innerHTML = [1, 2, 3, 4, 5, 6, 7, 8].map(n =>
    `<button type="button" class="count-pill ${state.desiredSeatCount === n ? 'active' : ''}" data-seat-count="${n}">${n}</button>`
  ).join('');
  openModal('seatCountModal');
}

/* View 4: Seat Layout */
async function openSeatsView(showId) {
  try {
    const data = await api(`/api/shows/${encodeURIComponent(showId)}/seats`);
    state.activeShow = {
      showId: data.showId,
      theatreName: data.theatreName,
      screen: data.screen,
      dateLabel: data.dateLabel,
      time: data.time,
      format: data.format
    };
    state.seatTiers = data.tiers || [];
    state.occupiedSeats = new Set(data.occupiedSeats || []);
    state.selectedSeats.clear();
    renderSeatsView();
    showView('seats');
  } catch (err) {
    toast('Failed to load seat map: ' + err.message);
  }
}

function priceForSeat(seatId) {
  const row = seatId[0];
  for (const t of state.seatTiers) {
    if (t.rows.includes(row)) return t.price;
  }
  return 180;
}

function renderSeatsView() {
  const m = state.activeMovie;
  const s = state.activeShow;
  const matchingTheatre = state.theatreRows.find(t => t.name === s.theatreName);
  const altShows = matchingTheatre ? matchingTheatre.shows : [];

  const totalPrice = [...state.selectedSeats].reduce((sum, id) => sum + priceForSeat(id), 0);

  const canvasHtml = state.seatTiers.map(tier => {
    const isRecliner = tier.name === 'RECLINER';
    const aisleAfter = isRecliner ? 4 : 6;
    const rowsHtml = tier.rows.map(row => {
      let cols = '';
      for (let num = 1; num <= tier.seatsPerRow; num++) {
        if (num === aisleAfter + 1) cols += '<span class="bms-aisle"></span>';
        const id = `${row}${num}`;
        const sold = state.occupiedSeats.has(id);
        const sel = state.selectedSeats.has(id);
        cols += `<button type="button" class="bms-seat ${isRecliner ? 'recliner' : ''} ${sold ? 'sold' : ''} ${sel ? 'selected' : ''}" data-seat="${id}" ${sold ? 'disabled' : ''}>${num}</button>`;
      }
      return `<div class="bms-seat-row"><span class="bms-row-lbl">${row}</span>${cols}<span class="bms-row-lbl">${row}</span></div>`;
    }).join('');
    return `<div class="seat-tier-head">${esc(tier.name)} &mdash; ${formatINR(tier.price)}</div>${rowsHtml}`;
  }).join('');

  document.getElementById('viewSeats').innerHTML = `
    <div class="seat-page">
      <div class="seat-topbar">
        <div class="container seat-topbar-inner">
          <div class="seat-top-left">
            <button type="button" class="back-icon-btn" data-back-showtimes="1" aria-label="Back">&larr;</button>
            <div>
              <h2>${esc(m.title)} <span style="opacity:.75;font-size:.82rem;">(${esc(m.certificate)})</span></h2>
              <p>${esc(s.theatreName)} | ${esc(s.dateLabel)}, ${esc(s.time)} &bull; ${esc(s.format)}</p>
            </div>
          </div>
          <button type="button" class="ticket-count-chip" id="editSeatCountBtn">&#9998; ${state.desiredSeatCount} ${state.desiredSeatCount === 1 ? 'Ticket' : 'Tickets'}</button>
        </div>
      </div>

      <div class="seat-slot-strip">
        <div class="container seat-slot-inner">
          ${altShows.map(slot => `
            <button type="button" class="mini-slot ${slot.showId === s.showId ? 'active' : ''}" data-switch-show="${esc(slot.showId)}">${esc(slot.time)}</button>
          `).join('')}
        </div>
      </div>

      <div class="seat-canvas">
        ${canvasHtml}
        <div class="screen-bottom">
          <div class="screen-trapezoid"></div>
          <p>All eyes this way please!</p>
        </div>
        <div class="seat-legend-bar">
          <span><i class="sq avail"></i> Available</span>
          <span><i class="sq sel"></i> Selected</span>
          <span><i class="sq sold"></i> Sold</span>
        </div>
      </div>

      <div class="seat-floating-bar ${state.selectedSeats.size ? '' : 'hidden'}">
        <button type="button" id="proceedCheckoutBtn" class="btn-bms pay-bar-btn">Pay ${formatINR(totalPrice)}</button>
      </div>
    </div>
  `;
}

function smartSelectSeat(seatId) {
  const row = seatId[0];
  const clickedNum = parseInt(seatId.slice(1), 10);
  const tier = state.seatTiers.find(t => t.rows.includes(row));
  if (!tier) return;

  // Toggle off if already selected when single-clicking
  if (state.selectedSeats.has(seatId) && state.desiredSeatCount === 1) {
    state.selectedSeats.delete(seatId);
    renderSeatsView();
    return;
  }

  // BookMyShow-style contiguous auto-fill starting from clicked seat
  const needed = state.desiredSeatCount;
  if (state.selectedSeats.size >= needed) state.selectedSeats.clear();

  let picked = 0;
  for (let n = clickedNum; n <= tier.seatsPerRow && state.selectedSeats.size < needed; n++) {
    const id = `${row}${n}`;
    if (state.occupiedSeats.has(id)) break;
    state.selectedSeats.add(id);
    picked++;
  }
  if (picked === 0) state.selectedSeats.add(seatId);
  renderSeatsView();
}

/* View 5: Order Summary & F&B Checkout */
function openCheckoutView() {
  state.snackQty = {};
  state.promoCode = '';
  renderCheckoutView();
  showView('checkout');
}

function computeTotals() {
  const seats = [...state.selectedSeats].sort();
  const ticketSubtotal = seats.reduce((sum, id) => sum + priceForSeat(id), 0);
  let snackTotal = 0;
  const snackLines = [];
  for (const sn of state.snacks) {
    const q = state.snackQty[sn.id] || 0;
    if (q > 0) {
      snackLines.push({ ...sn, quantity: q, lineTotal: sn.price * q });
      snackTotal += sn.price * q;
    }
  }
  const baseFee = seats.length * state.baseFeePerSeat;
  const gst = Math.round(baseFee * state.gstRate);
  let discount = 0;
  let validPromo = '';
  if (state.promoCode) {
    const offer = state.offers.find(o => o.code === state.promoCode.toUpperCase());
    if (offer && (ticketSubtotal + snackTotal) >= offer.minOrder) {
      validPromo = offer.code;
      discount = offer.type === 'FLAT'
        ? offer.value
        : Math.min(250, Math.round((ticketSubtotal + snackTotal) * (offer.value / 100)));
    }
  }
  const total = Math.max(0, ticketSubtotal + snackTotal + baseFee + gst - discount);
  return { seats, ticketSubtotal, snackLines, snackTotal, baseFee, gst, validPromo, discount, total };
}

function renderCheckoutView() {
  const m = state.activeMovie;
  const s = state.activeShow;
  const t = computeTotals();
  const categories = ['All', ...new Set(state.snacks.map(x => x.category))];
  const visibleSnacks = state.fbCategory === 'All'
    ? state.snacks
    : state.snacks.filter(x => x.category === state.fbCategory);

  document.getElementById('viewCheckout').innerHTML = `
    <div class="container checkout-shell">
      <button type="button" class="btn-outline" style="margin-bottom:1rem;" data-back-seats="1">&larr; Modify Seats</button>
      <div class="checkout-grid">
        <div class="fb-panel">
          <div class="fb-head">
            <h2>Grab a <span style="color:var(--bms-red);">bite!</span></h2>
            <p>Now get your favourite combos ready before the show starts.</p>
          </div>
          <div class="fb-tabs">
            ${categories.map(c => `<button type="button" class="fb-tab ${state.fbCategory === c ? 'active' : ''}" data-fb-cat="${esc(c)}">${esc(c)}</button>`).join('')}
          </div>
          <div class="fb-grid">
            ${visibleSnacks.map(sn => {
              const q = state.snackQty[sn.id] || 0;
              return `
                <div class="fb-card">
                  <div>
                    <h4>${esc(sn.name)}</h4>
                    <p>${esc(sn.description)}</p>
                  </div>
                  <div class="fb-foot">
                    <span class="fb-price">${formatINR(sn.price)}</span>
                    ${q === 0
                      ? `<button type="button" class="btn-outline" style="padding:0.25rem 0.75rem;font-size:0.76rem;" data-sn-add="${esc(sn.id)}">Add</button>`
                      : `<div class="qty-ctrl"><button type="button" data-sn-dec="${esc(sn.id)}">&minus;</button><span>${q}</span><button type="button" data-sn-add="${esc(sn.id)}">+</button></div>`}
                  </div>
                </div>
              `;
            }).join('')}
          </div>
        </div>

        <aside class="summary-panel">
          <div class="summary-body">
            <p class="summary-kicker">BOOKING SUMMARY</p>
            <div class="sum-line">
              <div><strong>${esc(t.seats.join(', '))}</strong> <span style="color:#666c7b;">(${t.seats.length} ${t.seats.length === 1 ? 'Ticket' : 'Tickets'})</span><br><span style="font-size:0.74rem;color:#666c7b;">${esc(m.title)} &bull; ${esc(s.screen)}</span></div>
              <strong>${formatINR(t.ticketSubtotal)}</strong>
            </div>
            <div class="sum-line">
              <span>Convenience fees</span>
              <span>${formatINR(t.baseFee + t.gst)}</span>
            </div>
            <div class="sum-line muted">
              <span>Base Amount (${t.seats.length} &times; ₹${state.baseFeePerSeat}) + GST 18%</span>
              <span>₹${t.baseFee} + ₹${t.gst}</span>
            </div>
            ${t.snackLines.map(sl => `
              <div class="sum-line">
                <span>${esc(sl.name)} &times; ${sl.quantity}</span>
                <span>${formatINR(sl.lineTotal)}</span>
              </div>
            `).join('')}

            <div class="sum-divider"></div>
            <div class="promo-box">
              <input id="promoInput" type="text" placeholder="Enter promo code" value="${esc(state.promoCode)}" />
              <button type="button" id="applyPromoBtn">Apply</button>
            </div>
            <p class="promo-hint">Try: <strong>BMS150</strong>, <strong>FIRST100</strong>, or <strong>WEEKEND20</strong></p>

            ${t.discount > 0 ? `<div class="sum-line discount"><span>Promo (${esc(t.validPromo)})</span><span>&minus;${formatINR(t.discount)}</span></div>` : ''}
          </div>

          <div class="amount-payable">
            <span>Amount Payable</span>
            <span>${formatINR(t.total)}</span>
          </div>

          <div class="contact-box">
            <label class="bms-field">
              <span>Full Name</span>
              <input id="chkName" type="text" value="${esc(state.profile?.name || '')}" placeholder="e.g. Aarav Sharma" />
            </label>
            <label class="bms-field">
              <span>Email Address (for M-Ticket)</span>
              <input id="chkEmail" type="email" value="${esc(state.profile?.email || '')}" placeholder="e.g. aarav@example.com" />
            </label>
            <label class="bms-field">
              <span>Mobile Number</span>
              <input id="chkPhone" type="tel" value="${esc(state.profile?.phone || '')}" placeholder="e.g. 9876543210" />
            </label>
            <button type="button" id="openPayModalBtn" class="proceed-bar">
              <span>TOTAL: ${formatINR(t.total)}</span>
              <span>Proceed &rsaquo;</span>
            </button>
          </div>
        </aside>
      </div>
    </div>
  `;
}

function validateAndOpenPayment() {
  const name = document.getElementById('chkName').value.trim();
  const email = document.getElementById('chkEmail').value.trim();
  const phone = document.getElementById('chkPhone').value.trim();
  if (!name) { toast('Please enter your name.'); return; }
  if (!email || !email.includes('@')) { toast('Please enter a valid email address.'); return; }
  state.profile = { name, email, phone };
  localStorage.setItem('bms_profile', JSON.stringify(state.profile));
  document.getElementById('signInBtn').textContent = name.split(' ')[0];

  const t = computeTotals();
  document.getElementById('paymentModalAmount').textContent = formatINR(t.total);
  openModal('paymentModal');
}

async function finalizePayment() {
  const payBtn = document.getElementById('payNowBtn');
  const method = document.querySelector('input[name="payMethod"]:checked')?.value || 'UPI';
  payBtn.disabled = true;
  payBtn.textContent = 'Processing Payment...';

  try {
    if (state.pendingEvent) {
      const ev = state.pendingEvent;
      const booking = await api('/api/event-bookings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          eventId: ev.eventId,
          quantity: ev.quantity,
          promoCode: ev.promoCode || '',
          paymentMethod: method,
          customerName: ev.name,
          customerEmail: ev.email,
          customerPhone: ev.phone,
          city: state.city
        })
      });
      state.pendingEvent = null;
      state.bookings.unshift(booking);
      updateBookingBadge();
      closeModal('paymentModal');
      openTicketView(booking);
      toast(`Pass confirmed! Booking ID: ${booking.bookingId}`, 'ok');
    } else {
      const booking = await api('/api/bookings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          showId: state.activeShow.showId,
          language: state.selectedLang,
          seats: [...state.selectedSeats].sort(),
          snacks: state.snackQty,
          promoCode: state.promoCode,
          paymentMethod: method,
          customerName: state.profile.name,
          customerEmail: state.profile.email,
          customerPhone: state.profile.phone
        })
      });
      state.bookings.unshift(booking);
      updateBookingBadge();
      closeModal('paymentModal');
      openTicketView(booking);
      toast(`Tickets booked! ID: ${booking.bookingId}`, 'ok');
    }
  } catch (err) {
    toast(err.message);
  } finally {
    payBtn.disabled = false;
    payBtn.textContent = 'Pay Now';
  }
}

/* View 6: M-Ticket Confirmation */
function openTicketView(b) {
  state.activeTicket = b;
  const snackSummary = b.snacks && b.snacks.length
    ? b.snacks.map(s => `${s.name} x${s.quantity}`).join(', ')
    : 'None';

  document.getElementById('viewTicket').innerHTML = `
    <div class="ticket-page">
      <div class="mticket-status no-print">
        <span class="ok-pill">&#10003; BOOKING CONFIRMED</span>
        <h2>Your M-Ticket is Ready!</h2>
      </div>
      <div class="mticket-card">
        <div class="mticket-top">
          <div class="mticket-thumb">${posterSvg({ id: b.itemId, title: b.title, accentColor: b.accentColor, secondaryColor: b.secondaryColor }, 180, 270)}</div>
          <div>
            <h3>${esc(b.title)}</h3>
            <p>${esc(b.language)} &bull; ${esc(b.format)}</p>
            <p><strong>${esc(b.dateLabel)} | ${esc(b.time)}</strong></p>
            <p>${esc(b.venue)}</p>
            <p style="color:#888f9e;">${esc(b.city)}</p>
          </div>
        </div>
        <div class="mticket-cut"></div>
        <div class="mticket-qr-zone">
          ${qrSvg(b.bookingId)}
          <div class="mticket-id">BOOKING ID: ${esc(b.bookingId)}</div>
          <p class="mticket-seats">${b.seats.length} ${b.type === 'EVENT' ? 'Pass(es)' : 'Ticket(s)'} &bull; ${esc(b.seats.join(', '))}</p>
        </div>
        <div class="mticket-breakdown">
          <div class="sum-line"><span>Guest</span><strong>${esc(b.customerName)}</strong></div>
          <div class="sum-line"><span>Payment</span><span>${esc(b.paymentMethod)}</span></div>
          <div class="sum-line"><span>F&amp;B / Add-ons</span><span>${esc(snackSummary)}</span></div>
          ${b.discountAmount > 0 ? `<div class="sum-line discount"><span>Promo (${esc(b.promoCode)})</span><span>&minus;${formatINR(b.discountAmount)}</span></div>` : ''}
          <div class="sum-divider"></div>
          <div class="sum-line" style="font-size:0.95rem;margin:0;"><strong>Total Amount Paid</strong><strong style="color:var(--bms-red);">${formatINR(b.totalAmount)}</strong></div>
        </div>
      </div>

      <div class="mticket-actions no-print">
        <button type="button" class="btn-outline" onclick="window.print()">Print M-Ticket</button>
        <button type="button" class="btn-bms" data-go="home">Book More Movies</button>
      </div>
    </div>
  `;
  showView('ticket');
}

function openEventModal(eventId) {
  const e = state.events.find(x => x.id === eventId);
  if (!e) return;
  document.getElementById('eventModalCategory').textContent = e.category;
  document.getElementById('eventModalTitle').textContent = e.title;
  document.getElementById('eventModalBody').innerHTML = `
    <div style="border-radius:8px;overflow:hidden;margin-bottom:0.85rem;">${posterSvg(e, 400, 190)}</div>
    <p class="modal-sub" style="margin-bottom:0.4rem;"><strong>${esc(e.dateLabel)} | ${esc(e.time)}</strong> &bull; ${esc(e.venue)}</p>
    <p class="modal-sub">${esc(e.subtitle)} &bull; ${formatINR(e.price)} per pass</p>
    <form id="eventBookForm" class="stack-form">
      <label class="bms-field"><span>Number of Passes</span><input id="evQty" type="number" min="1" max="10" value="2" /></label>
      <label class="bms-field"><span>Full Name</span><input id="evName" type="text" value="${esc(state.profile?.name || '')}" required placeholder="e.g. Aarav Sharma" /></label>
      <label class="bms-field"><span>Email</span><input id="evEmail" type="email" value="${esc(state.profile?.email || '')}" required placeholder="e.g. aarav@example.com" /></label>
      <label class="bms-field"><span>Promo Code (optional)</span><input id="evPromo" type="text" placeholder="BMS150 / FIRST100" /></label>
      <button type="submit" class="btn-bms btn-full">Proceed to Pay</button>
    </form>
  `;
  openModal('eventModal');
  document.getElementById('eventBookForm').addEventListener('submit', ev => {
    ev.preventDefault();
    const qty = Math.max(1, Math.min(10, parseInt(document.getElementById('evQty').value || '1', 10)));
    const name = document.getElementById('evName').value.trim();
    const email = document.getElementById('evEmail').value.trim();
    const promo = document.getElementById('evPromo').value.trim().toUpperCase();
    state.profile = { name, email, phone: state.profile?.phone || '' };
    localStorage.setItem('bms_profile', JSON.stringify(state.profile));
    state.pendingEvent = { eventId: e.id, quantity: qty, name, email, phone: state.profile.phone, promoCode: promo };
    const sub = e.price * qty;
    const fee = qty * 25 + Math.round(qty * 25 * state.gstRate);
    document.getElementById('paymentModalAmount').textContent = formatINR(sub + fee);
    closeModal('eventModal');
    openModal('paymentModal');
  });
}

function updateBookingBadge() {
  const b = document.getElementById('bookingBadge');
  b.textContent = String(state.bookings.length);
  b.classList.toggle('hidden', state.bookings.length === 0);
}

async function openBookingsDrawer() {
  try {
    state.bookings = await api('/api/bookings');
    updateBookingBadge();
  } catch (_) {}
  const list = document.getElementById('bookingsDrawerList');
  if (!state.bookings.length) {
    list.innerHTML = `<div style="text-align:center;padding:3rem 1rem;color:#666c7b;"><p style="font-weight:700;color:#222;">No bookings yet</p><p>Your movie M-Tickets and event passes will appear here.</p></div>`;
  } else {
    list.innerHTML = state.bookings.map(b => `
      <div class="order-item">
        <div class="order-item-head">
          <h4>${esc(b.title)}</h4>
          <span class="order-id">${esc(b.bookingId)}</span>
        </div>
        <p class="order-meta">${esc(b.dateLabel)} | ${esc(b.time)} &bull; ${esc(b.city)}</p>
        <p class="order-meta">${esc(b.venue)}</p>
        <p class="order-meta"><strong>${esc(b.seats.join(', '))}</strong> (${esc(b.paymentMethod)})</p>
        <div class="order-actions">
          <strong style="color:var(--bms-red);">${formatINR(b.totalAmount)}</strong>
          <div style="display:flex;gap:0.45rem;">
            <button type="button" class="btn-outline" style="padding:0.28rem 0.65rem;font-size:0.75rem;" data-open-ticket="${esc(b.bookingId)}">M-Ticket</button>
            <button type="button" class="btn-outline" style="padding:0.28rem 0.65rem;font-size:0.75rem;color:#b91c1c;border-color:#fca5a5;" data-cancel-id="${esc(b.bookingId)}">Cancel</button>
          </div>
        </div>
      </div>
    `).join('');
  }
  openModal('bookingsDrawer');
}

function openCityModal() {
  document.getElementById('cityGrid').innerHTML = state.cities.map(c =>
    `<button type="button" class="city-tile ${state.city === c ? 'active' : ''}" data-pick-city="${esc(c)}"><span>&#127961;</span><span>${esc(c)}</span></button>`
  ).join('');
  openModal('cityModal');
}

function openOffersModal() {
  document.getElementById('offersModalList').innerHTML = state.offers.map(o => `
    <div class="offer-card">
      <div>
        <h4>${esc(o.title)}</h4>
        <p>${esc(o.description)}</p>
      </div>
      <button type="button" class="btn-bms" style="padding:0.4rem 0.85rem;font-size:0.76rem;" data-copy-code="${esc(o.code)}">${esc(o.code)}</button>
    </div>
  `).join('');
  openModal('offersModal');
}

function bindEvents() {
  document.getElementById('brandHomeBtn').addEventListener('click', () => switchTab('Movies'));
  document.getElementById('backToMoviesBtn').addEventListener('click', () => switchTab('Movies'));
  document.getElementById('seeAllEventsBtn').addEventListener('click', () => switchTab('Events'));
  document.getElementById('cityBtn').addEventListener('click', openCityModal);
  document.getElementById('myBookingsBtn').addEventListener('click', openBookingsDrawer);
  document.getElementById('signInBtn').addEventListener('click', () => {
    document.getElementById('profileName').value = state.profile?.name || '';
    document.getElementById('profileEmail').value = state.profile?.email || '';
    document.getElementById('profilePhone').value = state.profile?.phone || '';
    openModal('signInModal');
  });
  document.getElementById('offersNavBtn').addEventListener('click', openOffersModal);
  document.getElementById('stripOffersBtn').addEventListener('click', openOffersModal);
  document.getElementById('footerOffersBtn').addEventListener('click', openOffersModal);
  document.getElementById('giftCardsNavBtn').addEventListener('click', () => toast('Gift Cards coming soon — try promo code BMS150!'));
  document.getElementById('corporatesNavBtn').addEventListener('click', () => toast('Corporate bulk bookings available via BMS demo desk.'));

  document.getElementById('carouselPrev').addEventListener('click', () => {
    state.slideIndex = (state.slideIndex - 1 + SLIDES.length) % SLIDES.length;
    updateCarousel();
  });
  document.getElementById('carouselNext').addEventListener('click', () => {
    state.slideIndex = (state.slideIndex + 1) % SLIDES.length;
    updateCarousel();
  });

  ['langFilter', 'formatFilter', 'genreFilter'].forEach(id => {
    document.getElementById(id).addEventListener('change', e => {
      state[id] = e.target.value;
      renderHomeMovies();
    });
  });

  // Global search dropdown
  const searchInput = document.getElementById('globalSearch');
  const dropdown = document.getElementById('searchDropdown');
  searchInput.addEventListener('input', () => {
    const q = searchInput.value.trim().toLowerCase();
    if (!q) { dropdown.classList.add('hidden'); return; }
    const mHits = state.movies.filter(m => m.title.toLowerCase().includes(q) || m.genres.join(' ').toLowerCase().includes(q) || m.languages.join(' ').toLowerCase().includes(q));
    const eHits = state.events.filter(e => e.title.toLowerCase().includes(q) || e.category.toLowerCase().includes(q));
    const html = [
      ...mHits.map(m => `<button type="button" class="search-item" data-open-movie="${esc(m.id)}"><div><strong>${esc(m.title)}</strong><span>${esc(m.genres.join(', '))} &bull; ${esc(m.languages.join(', '))}</span></div><span class="search-type">Movie</span></button>`),
      ...eHits.map(e => `<button type="button" class="search-item" data-open-event="${esc(e.id)}"><div><strong>${esc(e.title)}</strong><span>${esc(e.venue)}</span></div><span class="search-type">${esc(e.category)}</span></button>`)
    ].join('');
    dropdown.innerHTML = html || '<div style="padding:0.9rem;font-size:0.84rem;color:#666c7b;">No matching movies or events.</div>';
    dropdown.classList.remove('hidden');
  });

  document.getElementById('signInForm').addEventListener('submit', e => {
    e.preventDefault();
    const name = document.getElementById('profileName').value.trim();
    const email = document.getElementById('profileEmail').value.trim();
    const phone = document.getElementById('profilePhone').value.trim();
    state.profile = { name, email, phone };
    localStorage.setItem('bms_profile', JSON.stringify(state.profile));
    document.getElementById('signInBtn').textContent = name.split(' ')[0];
    closeModal('signInModal');
    toast(`Welcome, ${name}!`, 'ok');
  });

  document.getElementById('selectSeatsConfirmBtn').addEventListener('click', () => {
    closeModal('seatCountModal');
    if (state.activeShow?.showId) openSeatsView(state.activeShow.showId);
  });

  document.getElementById('payNowBtn').addEventListener('click', finalizePayment);

  document.getElementById('payMethods').addEventListener('change', e => {
    document.querySelectorAll('.pay-option').forEach(el => el.classList.remove('active'));
    e.target.closest('.pay-option')?.classList.add('active');
  });

  document.body.addEventListener('click', async e => {
    if (!e.target.closest('.header-search-wrap')) dropdown.classList.add('hidden');

    const closeBtn = e.target.closest('[data-close]');
    if (closeBtn) { closeModal(closeBtn.dataset.close); return; }

    if (e.target.classList.contains('modal-backdrop') || e.target.classList.contains('drawer-backdrop')) {
      closeModal(e.target.id);
      return;
    }

    const tabBtn = e.target.closest('[data-tab]');
    if (tabBtn) { switchTab(tabBtn.dataset.tab); return; }

    const dotBtn = e.target.closest('[data-dot]');
    if (dotBtn) { state.slideIndex = parseInt(dotBtn.dataset.dot, 10); updateCarousel(); return; }

    const slideAction = e.target.closest('[data-slide-action]');
    if (slideAction) {
      const s = SLIDES[parseInt(slideAction.dataset.slideAction, 10)];
      if (s.movieId) openMovieDetail(s.movieId);
      else if (s.action === 'offers') openOffersModal();
      else if (s.tab) switchTab(s.tab);
      return;
    }

    const goBtn = e.target.closest('[data-go]');
    if (goBtn) { showView(goBtn.dataset.go); return; }

    const movieBtn = e.target.closest('[data-open-movie]');
    if (movieBtn) { dropdown.classList.add('hidden'); openMovieDetail(movieBtn.dataset.openMovie); return; }

    const eventBtn = e.target.closest('[data-open-event]');
    if (eventBtn) { dropdown.classList.add('hidden'); openEventModal(eventBtn.dataset.openEvent); return; }

    const startBook = e.target.closest('[data-start-book]');
    if (startBook && state.activeMovie) {
      openFormatSelector(state.activeMovie);
      return;
    }

    const pickLf = e.target.closest('[data-pick-lf]');
    if (pickLf) {
      const [lang, fmt] = pickLf.dataset.pickLf.split('|');
      state.selectedLang = lang;
      state.selectedFormat = fmt;
      closeModal('formatModal');
      await openShowtimesView();
      return;
    }

    const pickDate = e.target.closest('[data-pick-date]');
    if (pickDate) {
      state.selectedDate = pickDate.dataset.pickDate;
      await openShowtimesView();
      return;
    }

    const favBtn = e.target.closest('[data-fav]');
    if (favBtn) {
      const id = favBtn.dataset.fav;
      if (state.favTheatres.has(id)) state.favTheatres.delete(id);
      else state.favTheatres.add(id);
      localStorage.setItem('bms_favs', JSON.stringify([...state.favTheatres]));
      renderShowtimesView();
      return;
    }

    const pickShow = e.target.closest('[data-pick-show]');
    if (pickShow) {
      state.activeShow = { showId: pickShow.dataset.pickShow };
      openSeatCountModal();
      return;
    }

    const scBtn = e.target.closest('[data-seat-count]');
    if (scBtn) {
      state.desiredSeatCount = parseInt(scBtn.dataset.seatCount, 10);
      openSeatCountModal();
      return;
    }

    if (e.target.closest('#editSeatCountBtn')) { openSeatCountModal(); return; }
    if (e.target.closest('[data-back-showtimes]')) { await openShowtimesView(); return; }
    if (e.target.closest('[data-back-seats]')) { await openSeatsView(state.activeShow.showId); return; }

    const switchShow = e.target.closest('[data-switch-show]');
    if (switchShow) { await openSeatsView(switchShow.dataset.switchShow); return; }

    const seatBtn = e.target.closest('[data-seat]');
    if (seatBtn && !seatBtn.disabled) { smartSelectSeat(seatBtn.dataset.seat); return; }

    if (e.target.closest('#proceedCheckoutBtn')) { openCheckoutView(); return; }

    const fbCat = e.target.closest('[data-fb-cat]');
    if (fbCat) { state.fbCategory = fbCat.dataset.fbCat; renderCheckoutView(); return; }

    const snAdd = e.target.closest('[data-sn-add]');
    if (snAdd) {
      const id = snAdd.dataset.snAdd;
      state.snackQty[id] = Math.min(10, (state.snackQty[id] || 0) + 1);
      renderCheckoutView();
      return;
    }

    const snDec = e.target.closest('[data-sn-dec]');
    if (snDec) {
      const id = snDec.dataset.snDec;
      state.snackQty[id] = Math.max(0, (state.snackQty[id] || 0) - 1);
      renderCheckoutView();
      return;
    }

    if (e.target.closest('#applyPromoBtn')) {
      const code = document.getElementById('promoInput').value.trim().toUpperCase();
      state.promoCode = code;
      const t = computeTotals();
      if (t.discount > 0) toast(`Promo ${t.validPromo} applied! Saved ${formatINR(t.discount)}.`, 'ok');
      else if (code) toast('Code invalid or minimum order not reached.');
      renderCheckoutView();
      return;
    }

    if (e.target.closest('#openPayModalBtn')) { validateAndOpenPayment(); return; }

    const pickCity = e.target.closest('[data-pick-city]');
    if (pickCity) {
      state.city = pickCity.dataset.pickCity;
      localStorage.setItem('bms_city', state.city);
      document.getElementById('currentCityLabel').textContent = state.city;
      closeModal('cityModal');
      if (state.view === 'showtimes') await openShowtimesView();
      else if (state.activeTab !== 'Movies') switchTab(state.activeTab);
      toast(`City switched to ${state.city}`, 'ok');
      return;
    }

    const copyCode = e.target.closest('[data-copy-code]');
    if (copyCode) {
      state.promoCode = copyCode.dataset.copyCode;
      navigator.clipboard?.writeText(state.promoCode).catch(() => {});
      toast(`Promo code ${state.promoCode} copied!`, 'ok');
      closeModal('offersModal');
      if (state.view === 'checkout') renderCheckoutView();
      return;
    }

    const openTicket = e.target.closest('[data-open-ticket]');
    if (openTicket) {
      const b = state.bookings.find(x => x.bookingId === openTicket.dataset.openTicket);
      if (b) { closeModal('bookingsDrawer'); openTicketView(b); }
      return;
    }

    const cancelBtn = e.target.closest('[data-cancel-id]');
    if (cancelBtn) {
      const id = cancelBtn.dataset.cancelId;
      try {
        await api(`/api/bookings/${encodeURIComponent(id)}`, { method: 'DELETE' });
        state.bookings = state.bookings.filter(x => x.bookingId !== id);
        updateBookingBadge();
        await openBookingsDrawer();
        toast(`Booking ${id} cancelled & seats released.`, 'ok');
      } catch (err) {
        toast(err.message);
      }
      return;
    }
  });
}

init();
