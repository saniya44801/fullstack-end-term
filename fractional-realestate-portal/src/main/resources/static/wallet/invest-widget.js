(() => {
 const money=v=>`₹${Number(v).toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}`;
 async function mount(){
  const slot=document.querySelector("#invest-slot");if(!slot)return;
  const id=new URLSearchParams(location.search).get("id")||location.pathname.match(/\/market\/(\d+)/)?.[1];
  if(!id){slot.textContent="Property ID is missing from the URL.";return;}
  try{
   const p=await api.get(`/api/properties/${id}`), available=Number(p.unitsAvailable??(p.totalUnits-p.unitsSold)), price=Number(p.unitPrice);
   slot.innerHTML=`<section style="border:1px solid #dce2eb;border-radius:12px;padding:16px"><h3>Invest in this property</h3><p>Units available: <b id="iw-avail"></b></p><label>Units <input id="iw-units" type="number" min="1" step="1" value="1"></label><p>Total: <b id="iw-total"></b></p><button id="iw-go">Invest</button><p id="iw-msg" aria-live="polite"></p></section>`;
   const input=slot.querySelector("#iw-units"),total=slot.querySelector("#iw-total"),avail=slot.querySelector("#iw-avail"),msg=slot.querySelector("#iw-msg"),btn=slot.querySelector("#iw-go");
   avail.textContent=available;
   const update=()=>{const n=Number(input.value);total.textContent=Number.isInteger(n)&&n>0?money(n*price):"—";btn.disabled=!Number.isInteger(n)||n<1||n>available;};
   input.addEventListener("input",update);update();
   btn.addEventListener("click",async()=>{btn.disabled=true;msg.textContent="Processing…";try{
    const r=await api.post(`/api/properties/${id}/investments`,{units:Number(input.value)},{idempotent:true});
    msg.className="success";msg.textContent=`Success: ${r.units} units for ${money(r.amount)}.`;avail.textContent=r.unitsAvailable;input.max=r.unitsAvailable;update();
   }catch(e){msg.className="error";msg.textContent=e.code||e.message||"Investment failed.";btn.disabled=false;}});
  }catch(e){slot.textContent=e.code||e.message||"Could not load investment details.";}
 }
 document.addEventListener("DOMContentLoaded",mount);
})();
