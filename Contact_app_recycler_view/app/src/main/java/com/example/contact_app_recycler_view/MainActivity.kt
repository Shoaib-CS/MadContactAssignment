package com.example.contact_app_recycler_view

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

class MainActivity : AppCompatActivity(), ContactAdapter.OnContactActionListener {
    private lateinit var etName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etSearch: EditText
    private lateinit var btnSave: Button
    private lateinit var btnLoadContacts: Button
    private lateinit var btnSortAsc: Button
    private lateinit var btnSortDesc: Button
    private lateinit var btnSelectImage: Button
    private lateinit var ivNewContactImage: ImageView
    private lateinit var recyclerViewContacts: RecyclerView

    private lateinit var contactAdapter: ContactAdapter
    private val contactList = mutableListOf<Contact>()
    private var filteredList = mutableListOf<Contact>()
    
    private var selectedImageUri: Uri? = null
    private var currentTargetImageView: ImageView? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            selectedImageUri = it
            currentTargetImageView?.setImageURI(it)
        }
    }

    private val requestContactsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                loadContactsFromPhone()
            } else {
                Toast.makeText(this, "Contacts permission denied", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        etName = findViewById(R.id.etName)
        etPhone = findViewById(R.id.etPhone)
        etSearch = findViewById(R.id.etSearch)
        btnSave = findViewById(R.id.btnSave)
        btnLoadContacts = findViewById(R.id.btnLoadContacts)
        btnSortAsc = findViewById(R.id.btnSortAsc)
        btnSortDesc = findViewById(R.id.btnSortDesc)
        btnSelectImage = findViewById(R.id.btnSelectImage)
        ivNewContactImage = findViewById(R.id.ivNewContactImage)
        recyclerViewContacts = findViewById(R.id.recyclerViewContacts)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        filteredList.addAll(contactList)
        contactAdapter = ContactAdapter(filteredList, this)
        recyclerViewContacts.layoutManager = LinearLayoutManager(this)
        recyclerViewContacts.adapter = contactAdapter

        btnSelectImage.setOnClickListener {
            currentTargetImageView = ivNewContactImage
            pickImageLauncher.launch("image/*")
        }

        btnSave.setOnClickListener { saveContact() }
        btnLoadContacts.setOnClickListener { checkPermissionAndLoadContacts() }
        
        btnSortAsc.setOnClickListener { sortContacts(true) }
        btnSortDesc.setOnClickListener { sortContacts(false) }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterContacts(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun filterContacts(query: String) {
        val lowerCaseQuery = query.lowercase(Locale.getDefault())
        filteredList.clear()
        if (lowerCaseQuery.isEmpty()) {
            filteredList.addAll(contactList)
        } else {
            for (contact in contactList) {
                if (contact.name.lowercase(Locale.getDefault()).contains(lowerCaseQuery) ||
                    contact.phone.contains(lowerCaseQuery)) {
                    filteredList.add(contact)
                }
            }
        }
        contactAdapter.updateList(filteredList)
    }

    private fun sortContacts(ascending: Boolean) {
        if (ascending) {
            contactList.sortBy { it.name.lowercase(Locale.getDefault()) }
        } else {
            contactList.sortByDescending { it.name.lowercase(Locale.getDefault()) }
        }
        filterContacts(etSearch.text.toString())
    }

    private fun saveContact() {
        val name = etName.text.toString().trim()
        val phone = etPhone.text.toString().trim()

        if (!validateInputs(name, phone, etName, etPhone)) return

        val newContact = Contact(name, phone, selectedImageUri?.toString())
        contactList.add(newContact)
        filterContacts(etSearch.text.toString())
        
        Toast.makeText(this, "Contact saved", Toast.LENGTH_SHORT).show()
        etName.text.clear()
        etPhone.text.clear()
        ivNewContactImage.setImageResource(android.R.drawable.ic_menu_report_image)
        selectedImageUri = null
    }

    private fun validateInputs(name: String, phone: String, nameInput: EditText, phoneInput: EditText): Boolean {
        var isValid = true
        if (name.isEmpty()) {
            nameInput.error = "Name is required"
            isValid = false
        }
        if (phone.isEmpty()) {
            phoneInput.error = "Phone number is required"
            isValid = false
        }
        return isValid
    }

    override fun onItemClick(position: Int) {
        val contact = filteredList[position]
        Toast.makeText(this, "${contact.name}: ${contact.phone}", Toast.LENGTH_SHORT).show()
    }

    override fun onEditClick(position: Int) {
        showEditDialog(position)
    }

    override fun onDeleteClick(position: Int) {
        val contactToDelete = filteredList[position]
        AlertDialog.Builder(this)
            .setTitle("Delete Contact")
            .setMessage("Are you sure?")
            .setPositiveButton("Yes") { _, _ ->
                contactList.remove(contactToDelete)
                filterContacts(etSearch.text.toString())
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun checkPermissionAndLoadContacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            loadContactsFromPhone()
        } else {
            requestContactsPermission.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    private fun loadContactsFromPhone() {
        val loadedContacts = mutableListOf<Contact>()
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        val cursor = contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, null)

        cursor?.use {
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val phoneIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                val name = it.getString(nameIdx) ?: ""
                val phone = it.getString(phoneIdx) ?: ""
                if (name.isNotBlank()) loadedContacts.add(Contact(name, phone))
            }
        }
        contactList.clear()
        contactList.addAll(loadedContacts)
        filterContacts(etSearch.text.toString())
    }

    private fun showEditDialog(position: Int) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.activity_dialog_edit_item, null)
        val etEditName = dialogView.findViewById<EditText>(R.id.etEditName)
        val etEditPhone = dialogView.findViewById<EditText>(R.id.etEditPhone)
        val ivEditContactImage = dialogView.findViewById<ImageView>(R.id.ivEditContactImage)
        val btnChangeImage = dialogView.findViewById<Button>(R.id.btnChangeImage)

        val contact = filteredList[position]
        etEditName.setText(contact.name)
        etEditPhone.setText(contact.phone)
        
        if (contact.imageUri != null) {
            ivEditContactImage.setImageURI(Uri.parse(contact.imageUri))
        } else {
            ivEditContactImage.setImageResource(android.R.drawable.ic_menu_report_image)
        }

        currentTargetImageView = ivEditContactImage
        selectedImageUri = contact.imageUri?.let { Uri.parse(it) }

        btnChangeImage.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        AlertDialog.Builder(this)
            .setTitle("Edit Contact")
            .setView(dialogView)
            .setPositiveButton("Update") { _, _ ->
                val updatedName = etEditName.text.toString().trim()
                val updatedPhone = etEditPhone.text.toString().trim()
                if (validateInputs(updatedName, updatedPhone, etEditName, etEditPhone)) {
                    contact.name = updatedName
                    contact.phone = updatedPhone
                    contact.imageUri = selectedImageUri?.toString()
                    contactAdapter.notifyDataSetChanged()
                    // Reset for main screen
                    selectedImageUri = null
                    currentTargetImageView = null
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                // Reset for main screen
                selectedImageUri = null
                currentTargetImageView = null
            }
            .show()
    }
}