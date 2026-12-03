(() => {
 const $=id=>document.getElementById(id), money=v=>`₹${Number(v).toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2})}`;
 let page=0;
 async function balance(){const d=await api.get("/api/wallet");$("wallet-balance").textContent=money(d.balance);}
 async function ledger(reset=false){if(reset){page=0;$("ledger-rows").innerHTML="";}
  const d=await api.get(`/api/wallet/ledger?page=${page}&size=20`), body=$("ledger-rows");
  if(!d.content.length&&page===0)body.innerHTML='<tr><td colspan="5">No ledger entries yet.</td></tr>';
  d.content.forEach(r=>{const tr=document.createElement("tr");[new Date(r.created_at||r.createdAt).toLocaleString(),r.type,r.account,r.direction,money(r.amount)].forEach(v=>{const td=document.createElement("td");td.textContent=v??"";tr.appendChild(td);});body.appendChild(tr);});
 }
 document.addEventListener("DOMContentLoaded",async()=>{try{await balance();await ledger(true);}catch(e){$("wallet-balance").textContent="Unable to load";}
  $("deposit-form").addEventListener("submit",async e=>{e.preventDefault();const msg=$("deposit-message"),n=Number($("deposit-amount").value);
   if(!Number.isFinite(n)||n<.01||n>10000000){msg.className="error";msg.textContent="Enter ₹0.01 to ₹10,000,000.";return;}
   try{await api.post("/api/wallet/deposit",{amount:n.toFixed(2)},{idempotent:true});msg.className="success";msg.textContent="Deposit successful."; $("deposit-amount").value="";await balance();await ledger(true);}
   catch(err){msg.className="error";msg.textContent=err.code||err.message||"Deposit failed.";}
  });
  $("load-more").addEventListener("click",async()=>{page++;await ledger(false);});
 });
})();
