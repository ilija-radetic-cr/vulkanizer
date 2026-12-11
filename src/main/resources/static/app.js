// Progressive enhancement only: every business action is checked again on the server.
document.querySelectorAll('nav a').forEach(a=>{if(a.pathname===location.pathname)a.classList.add('active')});
let dirty=false;
document.querySelectorAll('form[data-dirty]').forEach(f=>f.addEventListener('input',()=>dirty=true));
window.addEventListener('beforeunload',e=>{if(dirty){e.preventDefault();e.returnValue=''}});
document.querySelectorAll('form').forEach(f=>f.addEventListener('submit',e=>{
 if(f.dataset.confirm&&!window.confirm(f.dataset.confirm)){e.preventDefault();return}
 dirty=false;f.querySelectorAll('button').forEach(b=>{b.disabled=true});
}));
window.addEventListener('pageshow',()=>document.querySelectorAll('button').forEach(b=>b.disabled=false));
document.querySelectorAll('form[data-storage]').forEach(form=>{
 const action=form.querySelector('[name=action]');
 const update=()=>form.querySelectorAll('[data-storage-for]').forEach(field=>{
  field.hidden=!field.dataset.storageFor.split(' ').includes(action.value);
 });
 action.addEventListener('change',update);
 update();
});

const portalSearch = document.querySelector('[data-portal-search]');
if (portalSearch) {
  const vehicle = portalSearch.elements.vehicle;
  const set = portalSearch.elements.set;
  const filterSets = () => {
    for (const option of set.options) {
      option.disabled = Boolean(vehicle.value && option.dataset.vehicle && option.dataset.vehicle !== vehicle.value);
      option.hidden = option.disabled;
      if (option.selected && option.disabled) set.value = '';
    }
  };
  const service = portalSearch.elements.service;
  const quantity = portalSearch.elements.quantity;
  const updateQuantity = () => {
    const fixed = service.selectedOptions[0]?.dataset.perUnit === 'false';
    quantity.readOnly = fixed;
    if (fixed) quantity.value = '1';
  };
  service.addEventListener('change', updateQuantity);
  updateQuantity();
  vehicle.addEventListener('change', filterSets);
  filterSets();
  portalSearch.addEventListener('input', () => {
    const previousOffer = document.querySelector('[data-portal-offer]');
    if (previousOffer) previousOffer.hidden = true;
  });
}

const dayField = document.querySelector('[data-portal-day]');
if (dayField) {
  const day = dayField.querySelector('select');
  const times = dayField.closest('form').elements.start;
  const groups = Array.from(times.querySelectorAll('optgroup'));
  const prompt = times.options[0];
  if (groups.length > 1) {
    for (const group of groups) day.add(new Option(group.label, group.label));
    const showDay = () => {
      times.replaceChildren(prompt, groups[day.selectedIndex]);
      times.value = '';
    };
    day.addEventListener('change', showDay);
    dayField.hidden = false;
    showDay();
  }
}

const booking = document.querySelector('[data-booking]');
if (booking) {
  const manual = booking.querySelector('[data-manual]');
  function showManualFields() {
    const chosen = booking.querySelector('[name=slot]:checked');
    manual.hidden = Boolean(chosen && chosen.value);
    manual.querySelectorAll('input,select').forEach(field => {
      field.disabled = manual.hidden;
      field.required = !manual.hidden;
    });
  }
  booking.querySelectorAll('[name=slot]').forEach(radio => radio.addEventListener('change', showManualFields));
  showManualFields();
}

document.querySelectorAll('form').forEach(form => {
  const customer = form.querySelector('[name=customer]');
  const vehicle = form.querySelector('[name=vehicle]');
  if (!customer || !vehicle) return;
  function filterChoices() {
    for (const field of [vehicle, form.querySelector('[name=set]')]) {
      field?.querySelectorAll('option[data-customer]').forEach(option => {
        const wrongVehicle = option.dataset.vehicle && vehicle.value && option.dataset.vehicle !== vehicle.value;
        option.disabled = option.dataset.customer !== customer.value || Boolean(wrongVehicle);
        option.hidden = option.disabled;
        if (option.disabled && option.selected) field.value = '';
      });
    }
  }
  customer.addEventListener('change', filterChoices);
  vehicle.addEventListener('change', filterChoices);
  filterChoices();
});

// Open the destination and its enclosing panels before the browser follows the link.
document.querySelectorAll('a[href^="#"]').forEach(link => {
  link.addEventListener('click', () => {
    let target = document.getElementById(link.hash.slice(1));
    while (target) {
      if (target.tagName === 'DETAILS') target.open = true;
      target = target.parentElement;
    }
  });
});

document.querySelectorAll('[data-placement]').forEach(panel => {
  const rows = Array.from(panel.querySelectorAll('[data-placement-row]'));
  const addButton = panel.querySelector('[data-add-location]');
  rows.slice(1).forEach(row => { row.hidden = true; });
  addButton.hidden = rows.length < 2;
  addButton.addEventListener('click', () => {
    const next = rows.find(row => row.hidden);
    if (next) {
      next.hidden = false;
      next.querySelector('select').focus();
    }
    addButton.hidden = !rows.some(row => row.hidden);
  });
});

document.querySelectorAll('[data-storage]').forEach(form => {
  const hint = form.querySelector('[data-primary-hint]');
  if (!hint) return;
  const updateDistribution = () => {
    const action = form.querySelector('[name=action]').value;
    const set = form.querySelector(action === 'EXCHANGE' ? '[name=incoming]' : '[name=set]');
    const total = Number(set.selectedOptions[0]?.dataset.quantity || 0);
    const additional = Array.from(form.querySelectorAll('[name^=extraQuantity]'))
      .reduce((sum, field) => sum + Number(field.value || 0), 0);
    hint.textContent = total ? `Komplet ima ${total} guma. Na prvoj lokaciji ostaje ${total - additional}.`
      : 'Izaberite komplet da vidite koliko guma ostaje na prvoj lokaciji.';
  };
  form.addEventListener('input', updateDistribution);
  form.addEventListener('change', updateDistribution);
  updateDistribution();
});

document.querySelectorAll('[data-storage]').forEach(form => {
  const action = form.querySelector('[name=action]');
  const set = form.querySelector('[name=set]');
  const options = form.querySelectorAll('option[data-capacity][data-occupied]');
  const updateLocations = () => {
    const releasesLocations = action.value === 'MOVE' || action.value === 'EXCHANGE';
    const allocation = new Map();
    const encoded = releasesLocations ? set.selectedOptions[0]?.dataset.allocation : '';
    if (encoded) encoded.split(',').forEach(entry => {
      const [locationId, quantity] = entry.split(':');
      allocation.set(locationId, Number(quantity));
    });
    options.forEach(option => {
      const capacity = Number(option.dataset.capacity);
      const available = capacity - Number(option.dataset.occupied) + (allocation.get(option.value) || 0);
      option.textContent = `${option.dataset.locationName} · slobodno ${available} / ${capacity}`;
    });
  };
  action.addEventListener('change', updateLocations);
  set.addEventListener('change', updateLocations);
  updateLocations();
});
