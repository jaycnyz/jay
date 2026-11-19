import './style.css';
import { cities, routes } from './data.js';
import { createGlobe } from './globe.js';

const $ = (id) => document.getElementById(id);
const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const cityList = $('city-list');
const cityCard = $('city-card');
const searchInput = $('city-search');
const searchResults = $('search-results');
const searchFeedback = $('search-feedback');
const rotationToggle = $('rotation-toggle');
const tooltip = $('city-tooltip');
const localTimeFormatters = new Map();
let selectedCity = null;
let rotationEnabled = !reducedMotion;
let resumeRotationTimer = null;
let globe;

$('city-total').textContent = String(cities.length).padStart(2, '0');
$('city-count').textContent = String(cities.length).padStart(2, '0');
$('route-count').textContent = String(routes.length).padStart(2, '0');
$('region-count').textContent = String(new Set(cities.map((city) => city.region)).size).padStart(2, '0');

cityList.innerHTML = cities.map((city, index) => `
  <button class="city-list-item" type="button" data-city-id="${city.id}" aria-pressed="false" aria-label="定位到${city.name}">
    <span class="city-list-index mono">${String(index + 1).padStart(2, '0')}</span>
    <span class="city-list-name"><strong>${city.name}</strong><small>${city.englishName}</small></span>
    <span class="city-list-code mono">${city.code}</span>
  </button>
`).join('');

function clearResumeTimer() {
  window.clearTimeout(resumeRotationTimer);
  resumeRotationTimer = null;
}

function setRotation(enabled) {
  clearResumeTimer();
  rotationEnabled = enabled && !reducedMotion;
  globe?.setAutoRotate(rotationEnabled);
  rotationToggle.classList.toggle('is-active', rotationEnabled);
  rotationToggle.setAttribute('aria-pressed', String(rotationEnabled));
  rotationToggle.setAttribute('aria-label', rotationEnabled ? '关闭自动旋转' : '开启自动旋转');
}

function scheduleRotationResume() {
  clearResumeTimer();
  if (!rotationEnabled || document.hidden) return;
  resumeRotationTimer = window.setTimeout(() => {
    globe?.setAutoRotate(true);
  }, 3000);
}

function formatCoordinate(value, positive, negative) {
  return `${Math.abs(value).toFixed(4)}° ${value >= 0 ? positive : negative}`;
}

function updateSelectedList() {
  document.querySelectorAll('.city-list-item').forEach((button) => {
    const isSelected = button.dataset.cityId === selectedCity?.id;
    button.classList.toggle('is-selected', isSelected);
    button.setAttribute('aria-pressed', String(isSelected));
  });
}

function selectCity(city, { focus = true, pause = true } = {}) {
  selectedCity = city;
  globe?.setSelectedCity(city.id);
  if (focus) globe?.focusCity(city);
  if (pause) setRotation(false);

  $('selected-city-code').textContent = city.code;
  $('selected-city-name').textContent = city.name;
  $('selected-city-english').textContent = `${city.englishName} · ${city.countryEnglish}`;
  $('selected-city-lat').textContent = formatCoordinate(city.lat, 'N', 'S');
  $('selected-city-lon').textContent = formatCoordinate(city.lon, 'E', 'W');
  $('selected-city-description').textContent = city.description;
  $('selected-city-region').textContent = city.region;
  cityCard.hidden = false;
  updateClocks();
  updateSelectedList();
}

function closeCityCard() {
  selectedCity = null;
  cityCard.hidden = true;
  globe?.setSelectedCity(null);
  updateSelectedList();
}

function hideSearchResults() {
  searchResults.hidden = true;
  searchInput.setAttribute('aria-expanded', 'false');
}

function normalizeQuery(value) {
  return value
    .toLocaleLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[\s\-_']/g, '')
    .trim();
}

function findCities(query) {
  const normalizedQuery = normalizeQuery(query);
  if (!normalizedQuery) return [];
  return cities.filter((city) => {
    const searchable = [
      city.name,
      city.englishName,
      city.country,
      city.countryEnglish,
      city.code,
      city.region,
      ...city.aliases,
    ];
    return searchable.some((value) => normalizeQuery(value).includes(normalizedQuery));
  });
}

function renderSearchResults() {
  const query = searchInput.value;
  const matches = findCities(query);
  searchFeedback.textContent = normalizeQuery(query) && matches.length === 0
    ? '未找到相关城市，试试“东京”或“Tokyo”。'
    : '';

  if (!normalizeQuery(query) || matches.length === 0) {
    hideSearchResults();
    return matches;
  }

  searchResults.innerHTML = matches.slice(0, 6).map((city) => `
    <button class="search-result" type="button" role="option" data-city-id="${city.id}" aria-selected="false">
      <span><strong>${city.name}</strong><small>${city.englishName} · ${city.country}</small></span>
      <span class="mono">${city.code}</span>
    </button>
  `).join('');
  searchResults.hidden = false;
  searchInput.setAttribute('aria-expanded', 'true');

  searchResults.querySelectorAll('.search-result').forEach((button) => {
    button.addEventListener('click', () => {
      const city = cities.find(({ id }) => id === button.dataset.cityId);
      searchInput.value = city.name;
      searchFeedback.textContent = '';
      hideSearchResults();
      selectCity(city);
    });
  });
  return matches;
}

cityList.addEventListener('click', (event) => {
  const button = event.target.closest('.city-list-item');
  if (!button) return;
  const city = cities.find(({ id }) => id === button.dataset.cityId);
  if (city) selectCity(city);
});

$('search-form').addEventListener('submit', (event) => {
  event.preventDefault();
  const matches = findCities(searchInput.value);
  if (matches.length > 0) {
    searchInput.value = matches[0].name;
    searchFeedback.textContent = '';
    hideSearchResults();
    selectCity(matches[0]);
  } else {
    searchFeedback.textContent = '未找到相关城市，试试“东京”或“Tokyo”。';
    hideSearchResults();
  }
});

searchInput.addEventListener('input', renderSearchResults);
searchInput.addEventListener('focus', renderSearchResults);
document.addEventListener('pointerdown', (event) => {
  if (!event.target.closest('.search-wrap')) hideSearchResults();
});

rotationToggle.addEventListener('click', () => setRotation(!rotationEnabled));
$('reset-view').addEventListener('click', () => {
  closeCityCard();
  hideSearchResults();
  searchInput.value = '';
  searchFeedback.textContent = '';
  globe?.resetView();
  setRotation(!reducedMotion);
});
$('close-city-card').addEventListener('click', closeCityCard);

document.addEventListener('keydown', (event) => {
  if (event.key !== 'Escape') return;
  hideSearchResults();
  searchFeedback.textContent = '';
  if (!cityCard.hidden) closeCityCard();
});

document.addEventListener('visibilitychange', () => {
  if (document.hidden) {
    clearResumeTimer();
    globe?.setAutoRotate(false);
  } else {
    scheduleRotationResume();
  }
});

const utcFormatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'UTC',
  hourCycle: 'h23',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
});

function getLocalTimeFormatter(timezone) {
  if (!localTimeFormatters.has(timezone)) {
    localTimeFormatters.set(timezone, new Intl.DateTimeFormat('zh-CN', {
      timeZone: timezone,
      hourCycle: 'h23',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
    }));
  }
  return localTimeFormatters.get(timezone);
}

function updateClocks() {
  const now = new Date();
  $('utc-clock').textContent = `${utcFormatter.format(now)} UTC`;
  if (selectedCity) {
    $('selected-city-time').textContent = getLocalTimeFormatter(selectedCity.timezone).format(now);
  }
}
updateClocks();
window.setInterval(() => {
  if (!document.hidden) updateClocks();
}, 1000);

try {
  globe = createGlobe($('globe-container'), {
    onCitySelect(city) {
      selectCity(city);
    },
    onHover(hover) {
      if (!hover) {
        tooltip.hidden = true;
        return;
      }
      tooltip.innerHTML = `${hover.city.name}<span>${hover.city.code}</span>`;
      tooltip.style.left = `${Math.min(hover.x, window.innerWidth - 155)}px`;
      tooltip.style.top = `${Math.min(hover.y, window.innerHeight - 55)}px`;
      tooltip.hidden = false;
    },
    onInteract() {
      clearResumeTimer();
      globe?.setAutoRotate(false);
      tooltip.hidden = true;
    },
    onInteractEnd() {
      scheduleRotationResume();
    },
  });
  setRotation(rotationEnabled);
  selectCity(cities[0], { focus: false, pause: false });
} catch (error) {
  console.error('Digital globe initialization failed:', error);
  $('webgl-error').hidden = false;
  setRotation(false);
  rotationToggle.disabled = true;
  $('reset-view').disabled = true;
}

if (import.meta.hot) {
  import.meta.hot.dispose(() => {
    clearResumeTimer();
    globe?.dispose();
  });
}
